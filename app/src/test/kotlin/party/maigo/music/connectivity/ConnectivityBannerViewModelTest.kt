package party.maigo.music.connectivity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.designsystem.component.MaigoConnectivityState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectivityBannerViewModelTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()
    }

    private val monitor = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(monitor, reachability)

    private fun TestScope.viewModel(online: Boolean): ConnectivityBannerViewModel {
        monitor.setOnline(online)
        return ConnectivityBannerViewModel(status, TestDispatcherProvider(dispatcher.dispatcher)).also { runCurrent() }
    }

    private fun TestScope.change(online: Boolean) {
        monitor.setOnline(online)
        runCurrent()
    }

    @Test
    fun `starts hidden when online and never shows back online`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        assertEquals(MaigoConnectivityState.Hidden, viewModel.state.value)
        advanceTimeBy(10_000)
        assertEquals(MaigoConnectivityState.Hidden, viewModel.state.value)
    }

    @Test
    fun `starts offline when offline`() = runTest(dispatcher.scheduler) {
        assertEquals(MaigoConnectivityState.NoConnection, viewModel(online = false).state.value)
    }

    @Test
    fun `losing the network shows offline`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        change(false)
        assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
    }

    @Test
    fun `reconnecting shows back online for exactly three seconds`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = false)
        change(true)
        assertEquals(MaigoConnectivityState.BackOnline, viewModel.state.value)
        advanceTimeBy(2_999)
        assertEquals(MaigoConnectivityState.BackOnline, viewModel.state.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(MaigoConnectivityState.Hidden, viewModel.state.value)
    }

    @Test
    fun `losing the network during back online goes offline and cancels the timer`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = false)
        change(true)
        advanceTimeBy(1_000)
        change(false)
        assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
        advanceTimeBy(5_000)
        assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
    }

    @Test
    fun `a second reconnection restarts the three seconds`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = false)
        change(true)
        advanceTimeBy(2_000)
        change(false)
        change(true)
        advanceTimeBy(2_000)
        assertEquals(MaigoConnectivityState.BackOnline, viewModel.state.value)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(MaigoConnectivityState.Hidden, viewModel.state.value)
    }

    private fun TestScope.fail() {
        reachability.reportFailure(DomainError.Unreachable)
        runCurrent()
    }

    private fun TestScope.answer() {
        reachability.reportSuccess()
        runCurrent()
    }

    @Test
    fun `a server that does not answer shows server unreachable even with a network`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        fail()
        assertEquals(MaigoConnectivityState.ServerUnreachable, viewModel.state.value)
    }

    @Test
    fun `a server that answers again shows server reachable again for three seconds`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        fail()
        answer()
        assertEquals(MaigoConnectivityState.ServerBackOnline, viewModel.state.value)
        advanceTimeBy(2_999)
        assertEquals(MaigoConnectivityState.ServerBackOnline, viewModel.state.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(MaigoConnectivityState.Hidden, viewModel.state.value)
    }

    @Test
    fun `the green step names the state that ended`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = false)
        change(true)
        assertEquals(MaigoConnectivityState.BackOnline, viewModel.state.value)
        advanceTimeBy(3_000)
        runCurrent()
        fail()
        answer()
        assertEquals(MaigoConnectivityState.ServerBackOnline, viewModel.state.value)
    }

    @Test
    fun `losing the network while the server is unreachable switches directly without a green step`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel(online = true)
            fail()
            change(false)
            assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
        }

    @Test
    fun `the network back while the server still does not answer switches directly to server unreachable`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel(online = false)
            fail()
            change(true)
            assertEquals(MaigoConnectivityState.ServerUnreachable, viewModel.state.value)
            answer()
            assertEquals(MaigoConnectivityState.ServerBackOnline, viewModel.state.value)
        }

    @Test
    fun `a server answering while there is no network stays on no connection`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        fail()
        change(false)
        answer()
        assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
    }

    @Test
    fun `no connection wins when both causes apply and the network return then shows server unreachable`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel(online = false)
            fail()
            assertEquals(MaigoConnectivityState.NoConnection, viewModel.state.value)
        }

    @Test
    fun `starts on server unreachable when the server is already unreachable`() = runTest(dispatcher.scheduler) {
        reachability.reportFailure(DomainError.Unreachable)
        assertEquals(MaigoConnectivityState.ServerUnreachable, viewModel(online = true).state.value)
    }

    @Test
    fun `an unreachable server during the green step goes back to server unreachable and cancels the timer`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel(online = false)
            change(true)
            advanceTimeBy(1_000)
            fail()
            assertEquals(MaigoConnectivityState.ServerUnreachable, viewModel.state.value)
            advanceTimeBy(5_000)
            assertEquals(MaigoConnectivityState.ServerUnreachable, viewModel.state.value)
        }
}
