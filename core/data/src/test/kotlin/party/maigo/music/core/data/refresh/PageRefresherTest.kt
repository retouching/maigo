package party.maigo.music.core.data.refresh

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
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
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PageRefresherTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val servers = FakeSessionServerRepository()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val session = SessionEvents(servers, RecordingLogger())
    private val clock = FakeClock(NOW)
    private val logger = RecordingLogger()
    private lateinit var database: MaigoDatabase
    private lateinit var refresher: PageRefresher

    /** What the next fetches answer, in order; the last one repeats. */
    private var answers = mutableListOf<Fetched<String>>(Fetched.of(AppResult.Success("page")))
    private var gate: CompletableDeferred<Unit>? = null
    private var ignoresCancellation = false
    private val fetched = mutableListOf<ServerCredentials>()
    private val written = mutableListOf<Pair<String, Long>>()
    private var fresh = false
    private var writeFailure: Exception? = null

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        refresher = PageRefresher(
            servers,
            database.pageDao(),
            connectivity,
            reachability,
            session,
            clock,
            TestDispatcherProvider(dispatcher),
            logger
        )
    }

    @After
    fun tearDown() = database.close()

    private suspend fun fetch(credentials: ServerCredentials): Fetched<String> {
        fetched += credentials
        gate?.let { if (ignoresCancellation) withContext(NonCancellable) { it.await() } else it.await() }
        return if (answers.size > 1) answers.removeAt(0) else answers.first()
    }

    private suspend fun write(value: String, now: Long) {
        writeFailure?.let { throw it }
        written += value to now
        fresh = true
    }

    private suspend fun refresh(
        force: Boolean = false,
        key: String = KEY,
        serverId: String = "s",
        isFresh: (suspend () -> Boolean)? = { fresh }
    ): AppResult<Unit> = refresher.refresh(
        serverId = serverId,
        key = key,
        force = force,
        isFresh = isFresh,
        fetch = ::fetch,
        write = ::write
    )

    private fun TestScope.parked(force: Boolean, key: String = KEY, serverId: String = "s") =
        async(start = CoroutineStart.UNDISPATCHED) { refresh(force, key, serverId) }

    /** A first refresh held at the gate, then a second one that only waits for the lock. */
    private fun TestScope.parkedPair(force: Boolean): Pair<Deferred<AppResult<Unit>>, Deferred<AppResult<Unit>>> {
        gate = CompletableDeferred()
        val first = parked(force)
        runCurrent()
        val second = parked(force)
        runCurrent()
        assertEquals(1, fetched.size)
        assertTrue(first.isActive && second.isActive)
        return first to second
    }

    private fun failure(error: DomainError) = Fetched.of<String>(AppResult.Failure(error))

    @Test
    fun `a refresh fetches with the saved credentials, writes with the clock and reports the server answered`() =
        runTest(dispatcher) {
            reachability.reportFailure(DomainError.Unreachable)

            assertEquals(AppResult.Success(Unit), refresh(force = true))

            assertEquals(listOf(ServerCredentials("https://music.example.org", "alice", "secret")), fetched)
            assertEquals(listOf("page" to NOW), written)
            assertFalse(reachability.unreachable.value)
        }

    @Test
    fun `a fresh cache makes no call, a forced refresh calls anyway`() = runTest(dispatcher) {
        fresh = true

        assertEquals(AppResult.Success(Unit), refresh())
        assertTrue(fetched.isEmpty())

        assertEquals(AppResult.Success(Unit), refresh(force = true))
        assertEquals(1, fetched.size)
    }

    @Test
    fun `without its own check a page is fresh for 15 minutes after its fetch`() = runTest(dispatcher) {
        assertEquals(AppResult.Success(Unit), refresh(isFresh = null))
        assertEquals(1, fetched.size)

        database.pageDao().replaceEntries("s", KEY, listOf("a"), NOW, 1, true)
        clock.advanceBy(15 * MINUTE)
        refresh(isFresh = null)
        assertEquals(1, fetched.size)

        clock.advanceBy(1)
        refresh(isFresh = null)
        assertEquals(2, fetched.size)
    }

    @Test
    fun `a freshness check that fails counts as stale and logs only its type`() = runTest(dispatcher) {
        assertEquals(AppResult.Success(Unit), refresh(isFresh = { throw IllegalStateException(KEY) }))

        assertEquals(1, fetched.size)
        assertEquals(1, logger.entries.size)
        assertFalse(logger.entries.single().message.contains(KEY))
    }

    @Test
    fun `a write that stamps its page through replaceEntries makes the next open free`() = runTest(dispatcher) {
        val stamping: suspend (String, Long) -> Unit = { value, now ->
            database.pageDao().replaceEntries("s", KEY, listOf(value), now, 1, true)
        }
        refresher.refresh("s", KEY, force = false, fetch = ::fetch, write = stamping)
        clock.advanceBy(MINUTE)

        assertEquals(
            AppResult.Success(Unit),
            refresher.refresh("s", KEY, force = false, fetch = ::fetch, write = stamping)
        )

        assertEquals(1, fetched.size)
        assertEquals(NOW, database.pageDao().fetch("s", KEY)?.fetchedAt)
    }

    @Test
    fun `a caller can shorten the freshness of its page`() = runTest(dispatcher) {
        database.pageDao().replaceEntries("s", KEY, listOf("a"), NOW, 1, true)
        clock.advanceBy(MINUTE + 1)

        refresher.refresh("s", KEY, force = false, maxAgeMillis = MINUTE, fetch = ::fetch, write = ::write)

        assertEquals(1, fetched.size)
    }

    @Test
    fun `two simultaneous refreshes make one call`() = runTest(dispatcher) {
        val (first, second) = parkedPair(force = false)

        gate?.complete(Unit)

        assertEquals(AppResult.Success(Unit), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(1, fetched.size)
        assertEquals(1, written.size)
    }

    @Test
    fun `a forced refresh that waited for a successful one does not call again`() = runTest(dispatcher) {
        val (first, second) = parkedPair(force = true)

        gate?.complete(Unit)

        assertEquals(AppResult.Success(Unit), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(1, fetched.size)
    }

    @Test
    fun `a waiting refresh calls again when the first one failed otherwise than on the network`() =
        runTest(dispatcher) {
            answers = mutableListOf(failure(DomainError.ServerError(500)))
            val (first, second) = parkedPair(force = false)

            gate?.complete(Unit)

            assertEquals(AppResult.Failure(DomainError.ServerError(500)), first.await())
            assertEquals(AppResult.Failure(DomainError.ServerError(500)), second.await())
            assertEquals(2, fetched.size)
        }

    @Test
    fun `a waiting refresh shares a failure on the network instead of calling again`() = runTest(dispatcher) {
        answers = mutableListOf(failure(DomainError.Unreachable))
        val (first, second) = parkedPair(force = true)

        gate?.complete(Unit)

        assertEquals(AppResult.Failure(DomainError.Unreachable), first.await())
        assertEquals(AppResult.Failure(DomainError.Unreachable), second.await())
        assertEquals(1, fetched.size)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a waiter calls again when the network went away and came back during the failed call`() = runTest(dispatcher) {
        answers = mutableListOf(failure(DomainError.Timeout), Fetched.of(AppResult.Success("page")))
        gate = CompletableDeferred()
        val first = parked(force = true)
        runCurrent()
        connectivity.setOnline(false)
        connectivity.setOnline(true)
        val second = parked(force = true)
        runCurrent()

        gate?.complete(Unit)

        assertEquals(AppResult.Failure(DomainError.Timeout), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(2, fetched.size)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `an unreachable server is called again even with a fresh cache`() = runTest(dispatcher) {
        fresh = true
        reachability.reportFailure(DomainError.Unreachable)

        assertEquals(AppResult.Success(Unit), refresh())

        assertEquals(1, fetched.size)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `offline answers no network without a call and without a report`() = runTest(dispatcher) {
        connectivity.setOnline(false)

        assertEquals(AppResult.Failure(DomainError.NetworkUnavailable), refresh(force = true))

        assertTrue(fetched.isEmpty())
        assertEquals(0, servers.credentialReads)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `offline with a fresh cache is a success without a call`() = runTest(dispatcher) {
        fresh = true
        connectivity.setOnline(false)

        assertEquals(AppResult.Success(Unit), refresh())
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `an answer that arrives after the refresh was cancelled reports nothing and writes nothing`() =
        runTest(dispatcher) {
            answers = mutableListOf(failure(DomainError.Unreachable))
            ignoresCancellation = true
            gate = CompletableDeferred()
            val call = parked(force = true)
            runCurrent()

            call.cancel()
            gate?.complete(Unit)
            runCurrent()

            assertFalse(reachability.unreachable.value)
            assertTrue(written.isEmpty())
        }

    @Test
    fun `a success that arrives after the refresh was cancelled does not clear the unreachable state`() =
        runTest(dispatcher) {
            reachability.reportFailure(DomainError.Unreachable)
            ignoresCancellation = true
            gate = CompletableDeferred()
            val call = parked(force = true)
            runCurrent()

            call.cancel()
            gate?.complete(Unit)
            runCurrent()

            assertTrue(reachability.unreachable.value)
            assertTrue(written.isEmpty())
        }

    @Test
    fun `cancelling the refresh that holds the lock lets the waiter call`() = runTest(dispatcher) {
        val (first, second) = parkedPair(force = false)

        first.cancel()
        runCurrent()
        assertEquals(2, fetched.size)
        gate?.complete(Unit)

        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(1, written.size)
    }

    @Test
    fun `rejected credentials sign the server out, send one event and return the error`() = runTest(dispatcher) {
        val events = mutableListOf<SessionEvent>()
        backgroundScope.launch { session.events.collect { events += it } }
        answers = mutableListOf(failure(DomainError.Unauthorized))
        reachability.reportFailure(DomainError.Unreachable)

        assertEquals(AppResult.Failure(DomainError.Unauthorized), refresh(force = true))
        runCurrent()

        assertEquals(listOf("s"), servers.signOutCalls)
        val rejected = SessionEvent.CredentialsRejected("https://music.example.org", "alice")
        assertEquals(listOf<SessionEvent>(rejected), events)
        // The refresher leaves the state alone: the server answered, and the sign-out clears it.
        assertTrue(reachability.unreachable.value)
        assertTrue(written.isEmpty())
    }

    @Test
    fun `a signed-out server is not called again`() = runTest(dispatcher) {
        answers = mutableListOf(failure(DomainError.Unauthorized))
        refresh(force = true)
        val reads = servers.credentialReads

        assertEquals(AppResult.Failure(DomainError.Unauthorized), refresh(force = true, key = "other"))

        assertEquals(1, fetched.size)
        assertEquals(reads, servers.credentialReads)
        assertEquals(listOf("s"), servers.signOutCalls)
    }

    @Test
    fun `rejected credentials that cannot be signed out return the failure of the sign-out`() = runTest(dispatcher) {
        servers.signOutResult = AppResult.Failure(DomainError.StorageError)
        answers = mutableListOf(failure(DomainError.Unauthorized))

        assertEquals(AppResult.Failure(DomainError.StorageError), refresh(force = true))
    }

    @Test
    fun `a failure on the network is reported even when the returned error is another one`() = runTest(dispatcher) {
        answers = mutableListOf(Fetched(AppResult.Failure(DomainError.ServerError(500)), DomainError.Timeout))

        assertEquals(AppResult.Failure(DomainError.ServerError(500)), refresh(force = true))

        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `an answer that is an error keeps an unreachable server unreachable`() = runTest(dispatcher) {
        reachability.reportFailure(DomainError.Unreachable)
        listOf(DomainError.Forbidden, DomainError.ServerError(500), DomainError.NotFound).forEach { error ->
            answers = mutableListOf(failure(error))

            assertEquals(AppResult.Failure(error), refresh(force = true))

            assertTrue("$error", reachability.unreachable.value)
        }
    }

    @Test
    fun `unreadable credentials are returned without a call`() = runTest(dispatcher) {
        servers.credentialsResult = AppResult.Failure(DomainError.StorageError)

        assertEquals(AppResult.Failure(DomainError.StorageError), refresh(force = true))

        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `a write that fails returns a storage error`() = runTest(dispatcher) {
        writeFailure = SQLiteFullException()
        assertEquals(AppResult.Failure(DomainError.StorageFull), refresh(force = true))

        writeFailure = IllegalStateException()
        assertEquals(AppResult.Failure(DomainError.StorageError), refresh(force = true))
    }

    @Test
    fun `a failed write lets a forced waiter call again`() = runTest(dispatcher) {
        writeFailure = IllegalStateException()
        val (first, second) = parkedPair(force = true)

        gate?.complete(Unit)

        assertEquals(AppResult.Failure(DomainError.StorageError), first.await())
        assertEquals(AppResult.Failure(DomainError.StorageError), second.await())
        assertEquals(2, fetched.size)
    }

    @Test
    fun `other keys and other servers do not wait for the lock`() = runTest(dispatcher) {
        database.serverDao().insert(ServerEntity("t", "OPEN_SUBSONIC", "t", "navidrome", "0.58.0", "1.16.1", true, 1L))
        gate = CompletableDeferred()
        val first = parked(force = true)
        val otherKey = parked(force = true, key = "other")
        val otherServer = parked(force = true, serverId = "t")
        runCurrent()

        assertEquals(3, fetched.size)
        gate?.complete(Unit)
        listOf(first, otherKey, otherServer).forEach { assertEquals(AppResult.Success(Unit), it.await()) }
    }

    @Test
    fun `a single result says whether it failed on the network`() {
        assertEquals(DomainError.Timeout, failure(DomainError.Timeout).networkFailure)
        assertEquals(DomainError.NetworkUnavailable, failure(DomainError.NetworkUnavailable).networkFailure)
        assertEquals(null, failure(DomainError.ServerError(500)).networkFailure)
        assertEquals(null, Fetched.of(AppResult.Success("page")).networkFailure)
    }

    private companion object {
        const val KEY = "album:a1"
        const val MINUTE = 60_000L
        const val NOW = 10_000_000L
    }
}
