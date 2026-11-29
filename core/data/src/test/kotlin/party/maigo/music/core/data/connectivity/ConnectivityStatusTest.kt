package party.maigo.music.core.data.connectivity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.model.DomainError

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectivityStatusTest {
    private val monitor = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(monitor, reachability)

    @Test
    fun `is online with a network and a server that answers`() = runTest {
        assertEquals(ConnectivityState.Online, status.current())
        assertEquals(ConnectivityState.Online, status.state.first())
    }

    @Test
    fun `has no connection without a network`() = runTest {
        monitor.setOnline(false)
        assertEquals(ConnectivityState.NoConnection, status.current())
        assertEquals(ConnectivityState.NoConnection, status.state.first())
    }

    @Test
    fun `has an unreachable server when the server does not answer`() = runTest {
        reachability.reportFailure(DomainError.Unreachable)
        assertEquals(ConnectivityState.ServerUnreachable, status.current())
        assertEquals(ConnectivityState.ServerUnreachable, status.state.first())
    }

    @Test
    fun `no connection wins over an unreachable server`() = runTest {
        reachability.reportFailure(DomainError.Unreachable)
        monitor.setOnline(false)
        assertEquals(ConnectivityState.NoConnection, status.current())
    }

    @Test
    fun `stays out of the online state until both causes are gone`() = runTest {
        monitor.setOnline(false)
        reachability.reportFailure(DomainError.Unreachable)
        monitor.setOnline(true)
        assertEquals(ConnectivityState.ServerUnreachable, status.current())
        reachability.reportSuccess()
        assertEquals(ConnectivityState.Online, status.current())
    }

    @Test
    fun `the network state is the one reported by the monitor`() = runTest {
        monitor.setOnline(false)
        assertEquals(false, status.online.value)
    }

    @Test
    fun `emits each change once`() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<ConnectivityState>()
        val job = launch { status.state.toList(seen) }
        monitor.setOnline(false)
        reachability.reportFailure(DomainError.Unreachable)
        monitor.setOnline(true)
        reachability.reportSuccess()
        job.cancel()
        assertEquals(
            listOf(
                ConnectivityState.Online,
                ConnectivityState.NoConnection,
                ConnectivityState.ServerUnreachable,
                ConnectivityState.Online
            ),
            seen
        )
    }
}
