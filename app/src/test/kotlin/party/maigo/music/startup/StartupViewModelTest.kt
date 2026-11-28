package party.maigo.music.startup

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.fakes.FakeAppDataResetter
import party.maigo.music.fakes.FakeServerRepository

@OptIn(ExperimentalCoroutinesApi::class)
class StartupViewModelTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()
    }

    private val repository = FakeServerRepository()
    private val resetter = FakeAppDataResetter()
    private val failed = ServerState.Failed(DomainError.StorageKeyLost)

    private fun TestScope.viewModel(): StartupViewModel = StartupViewModel(repository, resetter).also { runCurrent() }

    private suspend fun TestScope.send(state: ServerState) {
        repository.emit(state)
        runCurrent()
    }

    private suspend fun TestScope.failTwice(viewModel: StartupViewModel) {
        send(failed)
        viewModel.retry()
        runCurrent()
        send(failed)
    }

    @Test
    fun `starts in Loading and stays there while the repository loads`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        assertEquals(StartupState.Loading, viewModel.uiState.value)
        send(ServerState.Loading)
        assertEquals(StartupState.Loading, viewModel.uiState.value)
    }

    @Test
    fun `no server goes to NeedsServer`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.None)
        assertEquals(StartupState.NeedsServer, viewModel.uiState.value)
    }

    @Test
    fun `a stored server goes to Ready`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.Present(FakeServerRepository.server()))
        assertEquals(StartupState.Ready(FakeServerRepository.server()), viewModel.uiState.value)
    }

    @Test
    fun `adding a server moves NeedsServer to Ready`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.None)
        send(ServerState.Present(FakeServerRepository.server()))
        assertEquals(StartupState.Ready(FakeServerRepository.server()), viewModel.uiState.value)
    }

    @Test
    fun `a first failure offers only a retry`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(failed)
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = false),
            viewModel.uiState.value
        )
    }

    @Test
    fun `retry is busy, collects again, and a second failure marks retriedOnce`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(failed)

        viewModel.retry()
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = true),
            viewModel.uiState.value
        )
        runCurrent()
        assertEquals(2, repository.observations)
        send(ServerState.Loading)
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = true),
            viewModel.uiState.value
        )

        send(failed)
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false),
            viewModel.uiState.value
        )
    }

    @Test
    fun `a successful retry goes to Ready`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(failed)
        viewModel.retry()
        runCurrent()
        send(ServerState.Present(FakeServerRepository.server()))
        assertEquals(StartupState.Ready(FakeServerRepository.server()), viewModel.uiState.value)
    }

    @Test
    fun `retry is ignored while busy and outside a failure`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        viewModel.retry()
        runCurrent()
        assertEquals(1, repository.observations)

        send(failed)
        viewModel.retry()
        viewModel.retry()
        runCurrent()
        assertEquals(2, repository.observations)
    }

    @Test
    fun `reset is ignored until a retry has failed`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(failed)
        viewModel.reset()
        runCurrent()
        assertEquals(0, resetter.resets)
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = false),
            viewModel.uiState.value
        )
    }

    @Test
    fun `reset after a failed retry erases the data and goes to NeedsServer`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        failTwice(viewModel)
        resetter.gate = CompletableDeferred()

        viewModel.reset()
        runCurrent()
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = true),
            viewModel.uiState.value
        )
        viewModel.reset()
        viewModel.retry()
        runCurrent()
        assertEquals(1, resetter.resets)
        assertEquals(2, repository.observations)

        resetter.gate?.complete(Unit)
        runCurrent()
        assertEquals(3, repository.observations)
        send(ServerState.None)
        assertEquals(StartupState.NeedsServer, viewModel.uiState.value)
    }

    @Test
    fun `a failed reset returns to the failure screen with the reset still offered`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        failTwice(viewModel)
        resetter.result = AppResult.Failure(DomainError.StorageError)

        viewModel.reset()
        runCurrent()

        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = true, busy = false),
            viewModel.uiState.value
        )
        assertEquals(2, repository.observations)
    }

    @Test
    fun `after a reset a new failure starts over with only a retry`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        failTwice(viewModel)
        viewModel.reset()
        runCurrent()
        send(failed)
        assertEquals(
            StartupState.Failed(StartupFailure.KeyLost, retriedOnce = false, busy = false),
            viewModel.uiState.value
        )
    }

    @Test
    fun `each storage error maps to its failure cause`() = runTest(dispatcher.scheduler) {
        val causes = mapOf(
            DomainError.StorageKeyLost to StartupFailure.KeyLost,
            DomainError.StorageCorrupted to StartupFailure.Corrupted,
            DomainError.StorageFull to StartupFailure.Full,
            DomainError.StorageError to StartupFailure.Other
        )
        for ((error, cause) in causes) {
            val viewModel = viewModel()
            send(ServerState.Failed(error))
            assertEquals(StartupState.Failed(cause, retriedOnce = false, busy = false), viewModel.uiState.value)
        }
    }

    @Test
    fun `a full disk never offers the reset, even after several retries`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        val full = ServerState.Failed(DomainError.StorageFull)
        send(full)
        repeat(2) {
            viewModel.retry()
            runCurrent()
            send(full)
        }
        val state = viewModel.uiState.value as StartupState.Failed
        assertEquals(StartupState.Failed(StartupFailure.Full, retriedOnce = true, busy = false), state)
        assertFalse(state.canReset)

        viewModel.reset()
        runCurrent()
        assertEquals(0, resetter.resets)
    }

    @Test
    fun `a retry keeps the previous cause while busy and shows the new cause after`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.Failed(DomainError.StorageFull))
        viewModel.retry()
        assertEquals(
            StartupState.Failed(StartupFailure.Full, retriedOnce = false, busy = true),
            viewModel.uiState.value
        )
        runCurrent()
        send(ServerState.Failed(DomainError.StorageCorrupted))
        val state = viewModel.uiState.value as StartupState.Failed
        assertEquals(StartupFailure.Corrupted, state.cause)
        assertTrue(state.canReset)
    }
}
