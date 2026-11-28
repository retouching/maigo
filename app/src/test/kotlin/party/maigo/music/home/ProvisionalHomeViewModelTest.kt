package party.maigo.music.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.fakes.FakeServerRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ProvisionalHomeViewModelTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()
    }

    private val repository = FakeServerRepository()

    private fun TestScope.viewModel(): ProvisionalHomeViewModel {
        val viewModel = ProvisionalHomeViewModel(repository, TestDispatcherProvider(dispatcher.dispatcher))
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private suspend fun TestScope.send(state: ServerState) {
        repository.emit(state)
        runCurrent()
    }

    @Test
    fun `shows the name, the host only, the username and the server version`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.Present(FakeServerRepository.server(name = "Navidrome")))

        assertEquals(
            ProvisionalHomeUiState(
                name = "Navidrome",
                address = "music.example.org",
                username = "minami",
                version = "Navidrome 0.58.0"
            ),
            viewModel.uiState.value
        )
        assertEquals(listOf("s1"), repository.credentialCalls)
    }

    @Test
    fun `the version row falls back to what the server reported`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        send(ServerState.Present(FakeServerRepository.server(serverType = null, version = "0.58.0")))
        assertEquals("0.58.0", viewModel.uiState.value.version)

        send(ServerState.Present(FakeServerRepository.server(serverType = "gonic", version = null)))
        assertEquals("Gonic", viewModel.uiState.value.version)

        send(ServerState.Present(FakeServerRepository.server(serverType = null, version = null)))
        assertEquals(null, viewModel.uiState.value.version)
    }

    @Test
    fun `unreadable credentials keep the name and drop the address and username`() = runTest(dispatcher.scheduler) {
        repository.credentialsResult = AppResult.Failure(DomainError.StorageError)
        val viewModel = viewModel()
        send(ServerState.Present(FakeServerRepository.server()))

        assertEquals(ProvisionalHomeUiState(name = "Home", version = "Navidrome 0.58.0"), viewModel.uiState.value)
    }

    @Test
    fun `an IPv6 address keeps its brackets`() = runTest(dispatcher.scheduler) {
        repository.credentialsResult = AppResult.Success(
            ServerCredentials("http://[fd00::1]:4533", "minami", "secret")
        )
        val viewModel = viewModel()
        send(ServerState.Present(FakeServerRepository.server()))
        assertEquals("[fd00::1]", viewModel.uiState.value.address)
    }
}
