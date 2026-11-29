package party.maigo.music.core.data.refresh

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.model.DomainError

@OptIn(ExperimentalCoroutinesApi::class)
class PageRefreshRunnerTest {
    private val monitor = FakeConnectivityMonitor()
    private val status = ConnectivityStatus(monitor, ServerReachability())

    /** Each call waits on its own gate, so the test decides when and how it ends. */
    private val calls = CopyOnWriteArrayList<Pair<String, Boolean>>()
    private val gates = CopyOnWriteArrayList<CompletableDeferred<AppResult<Unit>>>()
    private var gated = false
    private var result: AppResult<Unit> = AppResult.Success(Unit)

    private val runner = PageRefreshRunner(status) { id, force ->
        calls += id to force
        if (gated) CompletableDeferred<AppResult<Unit>>().also { gates += it }.await() else result
    }

    private fun TestScope.serve(id: String = "srv") = backgroundScope.launch { runner.serve(id) }

    @Test
    fun `a start before serving gives one silent refresh once the server is served`() = runTest {
        runner.opened()
        runCurrent()
        assertTrue(calls.isEmpty())

        serve()
        runCurrent()

        assertEquals(listOf("srv" to false), calls)
    }

    @Test
    fun `each start while serving asks for one silent refresh`() = runTest {
        serve()
        runCurrent()
        assertTrue(calls.isEmpty())

        runner.opened()
        runCurrent()
        runner.opened()
        runCurrent()

        assertEquals(listOf("srv" to false, "srv" to false), calls)
    }

    @Test
    fun `a pull is forced and shows the indicator until the last pull ends`() = runTest {
        gated = true
        serve()
        runCurrent()

        runner.pull()
        runner.pull()
        runCurrent()
        assertEquals(listOf("srv" to true, "srv" to true), calls)
        assertTrue(runner.session.value.isRefreshing)

        gates[0].complete(AppResult.Success(Unit))
        runCurrent()
        assertTrue(runner.session.value.isRefreshing)
        gates[1].complete(AppResult.Success(Unit))
        runCurrent()
        assertFalse(runner.session.value.isRefreshing)
        assertEquals(0, runner.session.value.active)
    }

    @Test
    fun `a retry is forced and silent`() = runTest {
        gated = true
        serve()
        runCurrent()

        runner.retry()
        runCurrent()

        assertEquals(listOf("srv" to true), calls)
        assertFalse(runner.session.value.isRefreshing)
        assertEquals(1, runner.session.value.active)
    }

    @Test
    fun `pulls and retries before serving do nothing`() = runTest {
        runner.pull()
        runner.retry()
        runCurrent()

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `the return of the network refreshes silently, once per return`() = runTest {
        monitor.setOnline(false)
        serve()
        runCurrent()

        monitor.setOnline(true)
        runCurrent()
        assertEquals(listOf("srv" to false), calls)

        monitor.setOnline(false)
        runCurrent()
        assertEquals(1, calls.size)
        monitor.setOnline(true)
        runCurrent()
        assertEquals(2, calls.size)
    }

    @Test
    fun `a failure online can show the notification until dismissed, a success clears it`() = runTest {
        result = AppResult.Failure(DomainError.ServerError(0))
        serve()
        runCurrent()

        runner.retry()
        runCurrent()
        val failed = runner.session.value
        assertEquals(DomainError.ServerError(0), failed.failure)
        assertTrue(failed.showsError(contentShown = true, connection = ConnectivityState.Online))
        assertFalse(failed.showsError(contentShown = false, connection = ConnectivityState.Online))
        assertFalse(failed.showsError(contentShown = true, connection = ConnectivityState.NoConnection))

        runner.dismissError()
        assertFalse(runner.session.value.showsError(contentShown = true, connection = ConnectivityState.Online))

        runner.retry()
        runCurrent()
        assertTrue(runner.session.value.showsError(contentShown = true, connection = ConnectivityState.Online))

        result = AppResult.Success(Unit)
        runner.retry()
        runCurrent()
        assertNull(runner.session.value.failure)
        assertFalse(runner.session.value.showsError(contentShown = true, connection = ConnectivityState.Online))
    }

    @Test
    fun `a failure while offline never shows the notification`() = runTest {
        result = AppResult.Failure(DomainError.Unreachable)
        serve()
        runCurrent()
        monitor.setOnline(false)

        runner.retry()
        runCurrent()

        assertFalse(runner.session.value.failedOnline)
    }

    @Test
    fun `the empty state waits for a failure and follows its kind`() = runTest {
        gated = true
        serve()
        runCurrent()
        assertNull(runner.session.value.emptyState(ConnectivityState.Online))

        runner.retry()
        runCurrent()
        gates[0].complete(AppResult.Failure(DomainError.NetworkUnavailable))
        runCurrent()
        assertEquals(RefreshFailureKind.NoConnection, runner.session.value.emptyState(ConnectivityState.Online))
        assertEquals(
            RefreshFailureKind.ServerUnreachable,
            runner.session.value.copy(failure = DomainError.Timeout).emptyState(ConnectivityState.Online)
        )

        runner.retry()
        runCurrent()
        assertNull(runner.session.value.emptyState(ConnectivityState.Online), "loading again while it runs")
        gates[1].complete(AppResult.Failure(DomainError.ServerError(0)))
        runCurrent()
        assertEquals(RefreshFailureKind.LoadFailed, runner.session.value.emptyState(ConnectivityState.Online))
    }

    @Test
    fun `rejected credentials are not a failure, the session signs out elsewhere`() = runTest {
        result = AppResult.Failure(DomainError.Unauthorized)
        serve()
        runCurrent()

        runner.retry()
        runCurrent()

        assertNull(runner.session.value.failure)
        assertNull(runner.session.value.emptyState(ConnectivityState.Online))
    }

    @Test
    fun `stopping the service cancels the refresh in flight and a reset clears the session`() = runTest {
        gated = true
        val job = serve()
        runCurrent()
        runner.pull()
        runCurrent()
        assertTrue(runner.session.value.isRefreshing)

        job.cancel()
        runCurrent()
        assertEquals(0, runner.session.value.active)
        assertFalse(runner.session.value.isRefreshing)
        runner.pull()
        runCurrent()
        assertEquals(1, calls.size)

        runner.dismissError()
        runner.reset()
        assertEquals(RefreshSession(), runner.session.value)
    }
}
