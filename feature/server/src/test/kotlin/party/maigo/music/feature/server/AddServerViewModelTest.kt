package party.maigo.music.feature.server

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.feature.server.navigation.AddServerDestination

@OptIn(ExperimentalCoroutinesApi::class)
class AddServerViewModelTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()
    }

    private val repository = FakeServerRepository()

    private fun TestScope.viewModel(start: AddServerDestination = AddServerDestination()): AddServerViewModel {
        val viewModel = AddServerViewModel(repository, start)
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun TestScope.settle() {
        advanceUntilIdle()
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun TestScope.type(field: TextFieldState, text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun TestScope.fill(viewModel: AddServerViewModel, address: String = "https://music.example.org") {
        type(viewModel.addressState, address)
        type(viewModel.usernameState, "minami")
        type(viewModel.passwordState, "secret")
    }

    private fun rejected(address: String? = "https://music.example.org", username: String? = "minami") =
        AddServerDestination(address, username, credentialsRejected = true)

    @Test
    fun `a plain start has empty fields and no error`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        assertEquals("", viewModel.addressState.text.toString())
        assertEquals("", viewModel.usernameState.text.toString())
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `rejected credentials prefill the address and the username, leave the password empty and show the error`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel(rejected())
            assertEquals("https://music.example.org", viewModel.addressState.text.toString())
            assertEquals("minami", viewModel.usernameState.text.toString())
            assertEquals("", viewModel.passwordState.text.toString())
            assertEquals(DomainError.Unauthorized, viewModel.uiState.value.error)
            assertTrue(viewModel.uiState.value.credentialsInError)
            assertFalse(viewModel.uiState.value.canSubmit)
        }

    @Test
    fun `typing the password after a rejection clears the error and enables connect`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(rejected())
        type(viewModel.passwordState, "new-secret")
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.canSubmit)
        assertTrue(repository.validateCalls.isEmpty())
    }

    @Test
    fun `missing arguments leave the fields empty, the error still shows`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(rejected(address = null, username = null))
        assertEquals("", viewModel.addressState.text.toString())
        assertEquals("", viewModel.usernameState.text.toString())
        assertEquals(DomainError.Unauthorized, viewModel.uiState.value.error)
    }

    @Test
    fun `connect stays disabled until every field is filled`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.canSubmit)
        type(viewModel.addressState, "https://music.example.org")
        type(viewModel.usernameState, "minami")
        assertFalse(viewModel.uiState.value.canSubmit)
        type(viewModel.passwordState, "secret")
        assertTrue(viewModel.uiState.value.canSubmit)
        type(viewModel.usernameState, "  ")
        assertFalse(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `https goes straight to validation`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertFalse(viewModel.uiState.value.showCleartextDialog)
        assertEquals(listOf(Triple("https://music.example.org", "minami", "secret")), repository.validateCalls)
    }

    @Test
    fun `http asks first and cancel makes no call`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel, address = "HTTP://192.168.1.10:4533")
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertTrue(viewModel.uiState.value.showCleartextDialog)
        assertTrue(repository.validateCalls.isEmpty())
        viewModel.onAction(AddServerAction.DismissCleartext)
        settle()
        assertFalse(viewModel.uiState.value.showCleartextDialog)
        assertTrue(repository.validateCalls.isEmpty())
        assertEquals(AddServerStep.Credentials, viewModel.uiState.value.step)
    }

    @Test
    fun `the cleartext decision comes from the repository, with the address as typed`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel()
            fill(viewModel, address = "  HTTP://192.168.1.10:4533")
            viewModel.onAction(AddServerAction.Connect)
            settle()
            assertEquals(listOf("  HTTP://192.168.1.10:4533"), repository.consentCalls)
            assertTrue(viewModel.uiState.value.showCleartextDialog)

            // The view model holds no URL parsing of its own: an https address the repository flags asks too.
            repository.needsConsent = { true }
            viewModel.onAction(AddServerAction.DismissCleartext)
            fill(viewModel, address = "https://music.example.org")
            viewModel.onAction(AddServerAction.Connect)
            settle()
            assertTrue(viewModel.uiState.value.showCleartextDialog)
            assertTrue(repository.validateCalls.isEmpty())
        }

    @Test
    fun `a second connect during the consent check is ignored`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel)
        repository.needsConsent = { false }
        viewModel.onAction(AddServerAction.Connect)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertEquals(1, repository.consentCalls.size)
        assertEquals(1, repository.validateCalls.size)
    }

    @Test
    fun `http continue validates`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel, address = "http://192.168.1.10:4533")
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.ConfirmCleartext)
        settle()
        assertFalse(viewModel.uiState.value.showCleartextDialog)
        assertEquals(1, repository.validateCalls.size)
        assertEquals(AddServerStep.Naming, viewModel.uiState.value.step)
    }

    @Test
    fun `validation is busy while the call runs and a second connect is ignored`() = runTest(dispatcher.scheduler) {
        repository.validateGate = CompletableDeferred()
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertTrue(viewModel.uiState.value.isBusy)
        assertEquals(1, repository.validateCalls.size)
        repository.validateGate?.complete(Unit)
        settle()
        assertFalse(viewModel.uiState.value.isBusy)
        assertEquals(1, repository.validateCalls.size)
    }

    @Test
    fun `repeated cleartext confirmation makes one call`() = runTest(dispatcher.scheduler) {
        repository.validateGate = CompletableDeferred()
        val viewModel = viewModel()
        fill(viewModel, address = "http://192.168.1.10:4533")
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.ConfirmCleartext)
        viewModel.onAction(AddServerAction.ConfirmCleartext)
        settle()
        assertEquals(1, repository.validateCalls.size)
    }

    @Test
    fun `back and save are ignored while saving`() = runTest(dispatcher.scheduler) {
        repository.addGate = CompletableDeferred()
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.Save)
        settle()
        assertTrue(viewModel.uiState.value.isBusy)
        viewModel.onAction(AddServerAction.Back)
        viewModel.onAction(AddServerAction.Save)
        settle()
        assertEquals(AddServerStep.Naming, viewModel.uiState.value.step)
        assertEquals(1, repository.addCalls.size)
        repository.addGate?.complete(Unit)
        settle()
        assertTrue(viewModel.uiState.value.saved)
        assertEquals("", viewModel.passwordState.text.toString())
    }

    @Test
    fun `back is ignored while validating`() = runTest(dispatcher.scheduler) {
        repository.validateGate = CompletableDeferred()
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        viewModel.onAction(AddServerAction.Back)
        settle()
        assertTrue(viewModel.uiState.value.isBusy)
        assertEquals(AddServerStep.Credentials, viewModel.uiState.value.step)
    }

    @Test
    fun `alert error is cleared by editing any field`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Failure(DomainError.Timeout)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertEquals(DomainError.Timeout, viewModel.uiState.value.alertError)
        type(viewModel.usernameState, "other")
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `add server invalid config marks the name row without an alert`() = runTest(dispatcher.scheduler) {
        repository.addResult = AppResult.Failure(DomainError.InvalidConfig)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.Save)
        settle()
        assertTrue(viewModel.uiState.value.nameInError)
        assertNull(viewModel.uiState.value.alertError)
    }

    @Test
    fun `failure shows the error and stays on step one`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Failure(DomainError.Unreachable)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        val state = viewModel.uiState.value
        assertEquals(DomainError.Unreachable, state.error)
        assertEquals(DomainError.Unreachable, state.alertError)
        assertEquals(AddServerStep.Credentials, state.step)
        assertFalse(state.isBusy)
    }

    @Test
    fun `credential error marks the rows and editing clears it`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Failure(DomainError.Unauthorized)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertTrue(viewModel.uiState.value.credentialsInError)
        assertNull(viewModel.uiState.value.alertError)
        type(viewModel.passwordState, "other")
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `invalid url error is cleared by editing the address only`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Failure(DomainError.InvalidUrl)
        val viewModel = viewModel()
        fill(viewModel, address = "ftp://x")
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertTrue(viewModel.uiState.value.addressInError)
        type(viewModel.usernameState, "other")
        assertTrue(viewModel.uiState.value.addressInError)
        type(viewModel.addressState, "https://x")
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `navidrome success prefills the capitalized name`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        val state = viewModel.uiState.value
        assertEquals(AddServerStep.Naming, state.step)
        assertEquals("Navidrome", viewModel.nameState.text.toString())
        assertEquals("Navidrome 0.58.0", state.connectedServer)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `success without a type leaves the name empty and save disabled`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Success(FakeServerRepository.validated(serverType = null))
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertEquals("", viewModel.nameState.text.toString())
        assertFalse(viewModel.uiState.value.canSubmit)
        assertNull(viewModel.uiState.value.connectedServer)
        type(viewModel.nameState, "   ")
        assertFalse(viewModel.uiState.value.canSubmit)
        type(viewModel.nameState, " Home ")
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `back from naming returns to credentials and stores nothing`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.Back)
        settle()
        assertEquals(AddServerStep.Credentials, viewModel.uiState.value.step)
        assertTrue(repository.addCalls.isEmpty())
        assertEquals("minami", viewModel.usernameState.text.toString())
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `connected is set once per success, consumed, and set again after back and reconnect`() =
        runTest(dispatcher.scheduler) {
            val viewModel = viewModel()
            fill(viewModel)
            assertFalse(viewModel.uiState.value.connected)
            viewModel.onAction(AddServerAction.Connect)
            settle()
            assertTrue(viewModel.uiState.value.connected)
            // Survives recomposition: nothing but the consume action clears it.
            settle()
            assertTrue(viewModel.uiState.value.connected)
            viewModel.onAction(AddServerAction.ConnectedConsumed)
            settle()
            assertFalse(viewModel.uiState.value.connected)
            viewModel.onAction(AddServerAction.Back)
            settle()
            assertFalse(viewModel.uiState.value.connected)
            viewModel.onAction(AddServerAction.Connect)
            settle()
            assertTrue(viewModel.uiState.value.connected)
        }

    @Test
    fun `connected is not set when the validation fails`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Failure(DomainError.Unauthorized)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        assertFalse(viewModel.uiState.value.connected)
    }

    @Test
    fun `save stores the trimmed name and emits saved once`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        type(viewModel.nameState, "  Home  ")
        viewModel.onAction(AddServerAction.Save)
        settle()
        assertEquals(listOf("Home"), repository.addCalls)
        assertTrue(viewModel.uiState.value.saved)
        viewModel.onAction(AddServerAction.SavedConsumed)
        settle()
        assertFalse(viewModel.uiState.value.saved)
    }

    @Test
    fun `save failure shows the error on step two`() = runTest(dispatcher.scheduler) {
        repository.addResult = AppResult.Failure(DomainError.StorageError)
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.Save)
        settle()
        val state = viewModel.uiState.value
        assertEquals(DomainError.StorageError, state.alertError)
        assertEquals(AddServerStep.Naming, state.step)
        assertFalse(state.saved)
        assertFalse(state.isBusy)
    }

    @Test
    fun `empty name on save reports invalid config on the name row`() = runTest(dispatcher.scheduler) {
        repository.validateResult = AppResult.Success(FakeServerRepository.validated(serverType = null))
        val viewModel = viewModel()
        fill(viewModel)
        viewModel.onAction(AddServerAction.Connect)
        settle()
        viewModel.onAction(AddServerAction.Save)
        settle()
        assertTrue(viewModel.uiState.value.nameInError)
        assertTrue(repository.addCalls.isEmpty())
        type(viewModel.nameState, "Home")
        assertNull(viewModel.uiState.value.error)
    }
}
