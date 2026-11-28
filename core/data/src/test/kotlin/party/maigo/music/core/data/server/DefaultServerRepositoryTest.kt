package party.maigo.music.core.data.server

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import app.cash.turbine.test
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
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
        DefaultServerRepository(dao, secrets, provider, connectivity, clock, dispatchers, logger)

    private suspend fun validated(repo: DefaultServerRepository, raw: String = url): ValidatedServer =
        (repo.validate(raw, user, pass) as AppResult.Success).value

    private fun assertNoSecretInLogs() {
        val text = logger.entries.joinToString("\n") { "${it.message} ${it.throwable?.message.orEmpty()}" }
        listOf("secret-host", user, pass).forEach { assertFalse("log leaks $it", text.contains(it)) }
    }

    @Test
    fun `validate offline does not call the provider`() = runTest {
        connectivity.online = false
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
    fun `validate pings with the normalized url and flags cleartext`() = runTest {
        val repo = repository()
        val https = validated(repo, "secret-host.example/")
        assertFalse(https.isCleartext)
        assertEquals("https://secret-host.example", provider.pings.single().baseUrl)
        assertTrue(validated(repo, "http://192.168.1.10:4533").isCleartext)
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
            logger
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
            logger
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
            logger
        )
        val result = repo.addServer(validated(repo), "Home")
        assertEquals(AppResult.Failure(DomainError.StorageError), result)
        assertTrue(secrets.keys.isEmpty())
        assertEquals(null, database.serverDao().observeFirst().first())
    }
}
