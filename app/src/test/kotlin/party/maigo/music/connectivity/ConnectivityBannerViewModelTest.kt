package party.maigo.music.connectivity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.designsystem.component.MaigoConnectivityState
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

    private fun TestScope.viewModel(online: Boolean): ConnectivityBannerViewModel {
        monitor.setOnline(online)
        return ConnectivityBannerViewModel(monitor, TestDispatcherProvider(dispatcher.dispatcher)).also { runCurrent() }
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
        assertEquals(MaigoConnectivityState.Offline, viewModel(online = false).state.value)
    }

    @Test
    fun `losing the network shows offline`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(online = true)
        change(false)
        assertEquals(MaigoConnectivityState.Offline, viewModel.state.value)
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
        assertEquals(MaigoConnectivityState.Offline, viewModel.state.value)
        advanceTimeBy(5_000)
        assertEquals(MaigoConnectivityState.Offline, viewModel.state.value)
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
}
