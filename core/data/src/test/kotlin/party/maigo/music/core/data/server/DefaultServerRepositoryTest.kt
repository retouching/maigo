package party.maigo.music.core.data.server

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import app.cash.turbine.test
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.database.DatabaseKeyLostException
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerType
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.PingResult
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.FakeSecretStore
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultServerRepositoryTest {
    private val secrets = FakeSecretStore()
    private val provider = FakeMusicProvider()
    private val connectivity = FakeConnectivityMonitor()
    private val clock = FakeClock(1_234L)
    private val logger = RecordingLogger()
    private val origins = KnownServerOrigins()
    private val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
    private lateinit var database: MaigoDatabase

    private val url = "https://secret-host.example/navidrome"
    private val user = "alice-secret"
    private val pass = "hunter2-secret"

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = database.close()

    private fun repository(dao: ServerDao = database.serverDao()) =
        DefaultServerRepository(dao, secrets, provider, connectivity, clock, dispatchers, logger, origins)

    private suspend fun validated(repo: DefaultServerRepository, raw: String = url): ValidatedServer =
        (repo.validate(raw, user, pass) as AppResult.Success).value

    private fun assertNoSecretInLogs() {
        val text = logger.entries.joinToString("\n") { "${it.message} ${it.throwable?.message.orEmpty()}" }
        listOf("secret-host", user, pass).forEach { assertFalse("log leaks $it", text.contains(it)) }
    }

    @Test
    fun `validate offline does not call the provider`() = runTest {
        connectivity.setOnline(false)
        val result = repository().validate(url, user, pass)
        assertEquals(AppResult.Failure(DomainError.NetworkUnavailable), result)
        assertTrue(provider.pings.isEmpty())
    }

    @Test
    fun `validate rejects an invalid url without pinging`() = runTest {
        assertEquals(AppResult.Failure(DomainError.InvalidUrl), repository().validate("ftp://x", user, pass))
        assertTrue(provider.pings.isEmpty())
    }

    @Test
    fun `validate pings with the normalized url`() = runTest {
        val https = validated(repository(), "secret-host.example/")
        assertEquals("https://secret-host.example", provider.pings.single().baseUrl)
        assertEquals("https://secret-host.example", https.credentials.baseUrl)
    }

    @Test
    fun `validate keeps the https address the server answered from`() = runTest {
        provider.answeringBaseUrl = "https://secret-host.example/navidrome"
        val result = validated(repository(), "http://secret-host.example/navidrome")
        assertEquals("http://secret-host.example/navidrome", provider.pings.single().baseUrl)
        assertEquals("https://secret-host.example/navidrome", result.credentials.baseUrl)
        assertEquals(user, result.credentials.username)
        assertEquals(pass, result.credentials.password)
    }

    @Test
    fun `the saved server uses the https address after an upgrade`() = runTest {
        provider.answeringBaseUrl = "https://secret-host.example"
        val repo = repository()
        val added = (repo.addServer(validated(repo, "http://secret-host.example"), "Home") as AppResult.Success).value
        assertEquals("https://secret-host.example", (repo.credentials(added.id) as AppResult.Success).value.baseUrl)
    }

    @Test
    fun `needsCleartextConsent is true only for a plain http address, whatever the typing`() = runTest {
        val repo = repository()
        assertTrue(repo.needsCleartextConsent("http://192.168.1.10:4533"))
        assertTrue(repo.needsCleartextConsent("  HTTP://x.fr/"))
        assertFalse(repo.needsCleartextConsent("https://x.fr"))
        assertFalse(repo.needsCleartextConsent("x.fr"))
        assertFalse(repo.needsCleartextConsent("ftp://x.fr"))
        assertFalse(repo.needsCleartextConsent(""))
    }

    @Test
    fun `validate runs the connectivity check and the ping on the io dispatcher`() = runTest {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "io-test") }
        val threads = mutableListOf<String>()
        try {
            val io = object : party.maigo.music.core.common.DispatcherProvider {
                override val io = executor.asCoroutineDispatcher()
                override val default = io
                override val main = io
                override val mainImmediate = io
            }
            val spyConnectivity = object : party.maigo.music.core.data.connectivity.ConnectivityMonitor {
                override val online = kotlinx.coroutines.flow.MutableStateFlow(true)

                override fun isOnline(): Boolean {
                    threads += Thread.currentThread().name
                    return true
                }
            }
            val repo = DefaultServerRepository(
                database.serverDao(),
                secrets,
                provider,
                spyConnectivity,
                clock,
                io,
                logger,
                origins
            )
            repo.validate(url, user, pass)
            assertEquals(listOf("io-test"), threads)
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun `validate forwards a provider failure`() = runTest {
        provider.result = AppResult.Failure(DomainError.Unauthorized)
        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository().validate(url, user, pass))
    }

    @Test
    fun `validated server masks its secrets`() = runTest {
        val text = validated(repository()).toString()
        listOf("secret-host", user, pass).forEach { assertFalse(text.contains(it)) }
    }

    @Test
    fun `addServer stores the server and its credentials`() = runTest {
        val repo = repository()
        val added = (repo.addServer(validated(repo), "  Home  ") as AppResult.Success).value
        assertEquals("Home", added.name)
        assertEquals("navidrome", added.serverType)
        assertEquals(ServerType.OPEN_SUBSONIC, added.type)
        assertEquals(setOf("server/${added.id}/credentials"), secrets.keys)

        repo.observeCurrentServer().test {
            assertEquals(ServerState.Loading, awaitItem())
            assertEquals(ServerState.Present(added), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1_234L, database.serverDao().observeFirst().first()?.createdAt)
        val credentials = (repo.credentials(added.id) as AppResult.Success).value
        assertEquals(ServerCredentials("https://secret-host.example/navidrome", user, pass), credentials)
        assertNoSecretInLogs()
    }

    @Test
    fun `observeCurrentServer is None without a server`() = runTest {
        repository().observeCurrentServer().test {
            assertEquals(ServerState.Loading, awaitItem())
            assertEquals(ServerState.None, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `addServer with a blank name is InvalidConfig and stores nothing`() = runTest {
        val repo = repository()
        val result = repo.addServer(validated(repo), "   ")
        assertEquals(AppResult.Failure(DomainError.InvalidConfig), result)
        assertTrue(secrets.keys.isEmpty())
    }

    @Test
    fun `addServer removes the secret when Room fails`() = runTest {
        val failing = object : ServerDao by database.serverDao() {
            override suspend fun insert(entity: ServerEntity) = throw SQLiteConstraintException("boom")
        }
        val repo = repository(failing)
        val result = repo.addServer(validated(repo), "Home")
        assertEquals(AppResult.Failure(DomainError.StorageError), result)
        assertTrue(secrets.keys.isEmpty())
        assertNoSecretInLogs()
    }

    @Test
    fun `addServer leaves no row when the secret store fails`() = runTest {
        secrets.failWrites = true
        val repo = repository()
        val result = repo.addServer(validated(repo), "Home")
        assertEquals(AppResult.Failure(DomainError.StorageError), result)
        repo.observeCurrentServer().test {
            assertEquals(ServerState.Loading, awaitItem())
            assertEquals(ServerState.None, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNoSecretInLogs()
    }

    @Test
    fun `observeCurrentServer turns a lost database key into Failed`() = runTest {
        val lost = object : ServerDao by database.serverDao() {
            override fun observeFirst(): Flow<ServerEntity?> = flow { throw DatabaseKeyLostException("lost") }
        }
        repository(lost).observeCurrentServer().test {
            assertEquals(ServerState.Loading, awaitItem())
            assertEquals(ServerState.Failed(DomainError.StorageKeyLost), awaitItem())
            awaitComplete()
        }
        assertNoSecretInLogs()
    }

    @Test
    fun `observeCurrentServer turns any storage exception into Failed`() = runTest {
        val broken = object : ServerDao by database.serverDao() {
            override fun observeFirst(): Flow<ServerEntity?> = flow { throw IllegalStateException("corrupt") }
        }
        repository(broken).observeCurrentServer().test {
            assertEquals(ServerState.Loading, awaitItem())
            assertEquals(ServerState.Failed(DomainError.StorageError), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `observeCurrentServer reports a damaged database and a full disk by cause`() = runTest {
        val causes = mapOf(
            SQLiteDatabaseCorruptException("corrupt") to DomainError.StorageCorrupted,
            SQLiteFullException("full") to DomainError.StorageFull
        )
        for ((exception, expected) in causes) {
            val broken = object : ServerDao by database.serverDao() {
                override fun observeFirst(): Flow<ServerEntity?> = flow { throw exception }
            }
            repository(broken).observeCurrentServer().test {
                assertEquals(ServerState.Loading, awaitItem())
                assertEquals(ServerState.Failed(expected), awaitItem())
                awaitComplete()
            }
        }
    }

    @Test
    fun `credentials fail with StorageError when missing or unreadable`() = runTest {
        val repo = repository()
        assertEquals(AppResult.Failure(DomainError.StorageError), repo.credentials("nope"))
        secrets.write("server/bad/credentials", "not json".toByteArray())
        assertEquals(AppResult.Failure(DomainError.StorageError), repo.credentials("bad"))
        assertNoSecretInLogs()
    }

    @Test
    fun `credentials map a secret store exception to StorageError`() = runTest {
        val throwing = object : SecretStore {
            override suspend fun read(key: String): ByteArray? = throw IOException("keystore gone")
            override suspend fun write(key: String, value: ByteArray) = Unit
            override suspend fun delete(key: String) = Unit

            override suspend fun clear() = Unit
        }
        val repo = DefaultServerRepository(
            database.serverDao(),
            throwing,
            provider,
            connectivity,
            clock,
            dispatchers,
            logger,
            origins
        )
        assertEquals(AppResult.Failure(DomainError.StorageError), repo.credentials("x"))
    }

    @Test
    fun `credentials never log the content of a corrupt payload`() = runTest {
        secrets.write("server/bad/credentials", """{"baseUrl":"$url","username":"$user","password":""".toByteArray())
        assertEquals(AppResult.Failure(DomainError.StorageError), repository().credentials("bad"))
        assertTrue(logger.entries.isNotEmpty())
        assertTrue(logger.entries.all { it.throwable == null })
        assertNoSecretInLogs()
    }

    @Test
    fun `cancellation after a committed insert keeps the row and its secret`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val cancelling = object : ServerDao by database.serverDao() {
            override suspend fun insert(entity: ServerEntity) {
                database.serverDao().insert(entity)
                scope.cancel()
            }
        }
        val repo = repository(cancelling)
        val checked = validated(repo)
        val job = scope.launch { repo.addServer(checked, "Home") }
        job.join()
        assertTrue(job.isCancelled)
        val row = database.serverDao().observeFirst().first()
        assertEquals(1, secrets.keys.size)
        assertEquals(setOf("server/${row?.id}/credentials"), secrets.keys)
    }

    @Test
    fun `cancellation during the secret write removes the secret`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val cancellingStore = object : SecretStore {
            override suspend fun read(key: String): ByteArray? = secrets.read(key)

            override suspend fun write(key: String, value: ByteArray) {
                secrets.write(key, value)
                throw CancellationException("cancelled")
            }

            override suspend fun delete(key: String) = secrets.delete(key)

            override suspend fun clear() = secrets.clear()
        }
        val repo = DefaultServerRepository(
            database.serverDao(),
            cancellingStore,
            provider,
            connectivity,
            clock,
            dispatchers,
            logger,
            origins
        )
        val checked = validated(repo)
        val job = scope.launch { repo.addServer(checked, "Home") }
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(secrets.keys.isEmpty())
        assertEquals(null, database.serverDao().observeFirst().first())
    }

    @Test
    fun `cancellation thrown by the insert removes the secret and propagates`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val cancelling = object : ServerDao by database.serverDao() {
            override suspend fun insert(entity: ServerEntity) = throw CancellationException("cancelled")
        }
        val repo = repository(cancelling)
        val checked = validated(repo)
        var result: AppResult<Server>? = null
        val job = scope.launch { result = repo.addServer(checked, "Home") }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(null, result)
        assertTrue(secrets.keys.isEmpty())
    }

    @Test
    fun `a failing secret write that persisted is rolled back`() = runTest {
        val writeThenFail = object : SecretStore {
            override suspend fun read(key: String): ByteArray? = secrets.read(key)

            override suspend fun write(key: String, value: ByteArray) {
                secrets.write(key, value)
                throw IOException("disk full")
            }

            override suspend fun delete(key: String) = secrets.delete(key)

            override suspend fun clear() = secrets.clear()
        }
        val repo = DefaultServerRepository(
            database.serverDao(),
            writeThenFail,
            provider,
            connectivity,
            clock,
            dispatchers,
            logger,
            origins
        )
        val result = repo.addServer(validated(repo), "Home")
        assertEquals(AppResult.Failure(DomainError.StorageError), result)
        assertTrue(secrets.keys.isEmpty())
        assertEquals(null, database.serverDao().observeFirst().first())
    }

    private fun known(raw: String) = origins.contains(raw.toHttpUrl())

    @Test
    fun `validate knows the origin only while the ping runs, success or failure`() = runTest {
        val during = mutableListOf<Boolean>()
        val spy = object : MusicProvider by provider {
            override suspend fun ping(credentials: ServerCredentials): AppResult<PingResult> {
                during += known(url)
                return provider.ping(credentials)
            }
        }
        val repo = DefaultServerRepository(
            database.serverDao(),
            secrets,
            spy,
            connectivity,
            clock,
            dispatchers,
            logger,
            origins
        )
        repo.validate(url, user, pass)
        assertFalse(known(url))
        provider.result = AppResult.Failure(DomainError.Unauthorized)
        repo.validate(url, user, pass)
        assertFalse(known(url))
        assertEquals(listOf(true, true), during)
    }

    @Test
    fun `addServer registers the saved origin`() = runTest {
        val repo = repository()
        repo.addServer(validated(repo), "Home")
        assertTrue(known(url))
    }

    @Test
    fun `observing a saved server registers its origin, none clears it`() = runTest {
        val repo = repository()
        repo.addServer(validated(repo), "Home")
        origins.setSaved(emptyList())
        repo.observeCurrentServer().first { it is ServerState.Present }
        assertTrue(known(url))
        database.clearAllTables()
        repo.observeCurrentServer().first { it is ServerState.None }
        assertFalse(known(url))
    }

    @Test
    fun `unreadable credentials leave no origin known`() = runTest {
        val repo = repository()
        val added = (repo.addServer(validated(repo), "Home") as AppResult.Success).value
        assertTrue(known(url))
        secrets.delete("server/${added.id}/credentials")
        repo.observeCurrentServer().first { it is ServerState.Present }
        assertFalse(known(url))
    }

    @Test
    fun `a failing database read clears the origins`() = runTest {
        val repo = repository()
        repo.addServer(validated(repo), "Home")
        val failing = object : ServerDao by database.serverDao() {
            override fun observeFirst(): Flow<ServerEntity?> = flow { throw IllegalStateException("boom") }
        }
        val state = repository(failing).observeCurrentServer().first { it !is ServerState.Loading }
        assertTrue(state is ServerState.Failed)
        assertFalse(known(url))
    }

    @Test
    fun `a refresh that starts before a reset and ends after it leaves no origin`() = runTest {
        val repo = repository()
        repo.addServer(validated(repo), "Home")
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        val gated = object : SecretStore by secrets {
            override suspend fun read(key: String): ByteArray? {
                entered.complete(Unit)
                gate.await()
                return secrets.read(key)
            }
        }
        origins.clearSaved()
        val slow = DefaultServerRepository(
            database.serverDao(),
            gated,
            provider,
            connectivity,
            clock,
            dispatchers,
            logger,
            origins
        )
        val job = launch { slow.observeCurrentServer().first { it is ServerState.Present } }
        entered.await()
        origins.clearSaved()
        gate.complete(Unit)
        job.join()
        assertFalse(known(url))
    }
}
