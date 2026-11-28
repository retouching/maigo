package party.maigo.music.feature.server

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.model.DomainError

private const val STOP_TIMEOUT_MILLIS = 5_000L

private val fieldErrors = setOf(DomainError.InvalidUrl, DomainError.Unauthorized, DomainError.InvalidConfig)

/**
 * Two-step add-server flow. The fields are `TextFieldState`s held in memory only: nothing goes through
 * `SavedStateHandle`, so a form survives rotation but not process death.
 */
@HiltViewModel
class AddServerViewModel @Inject constructor(private val repository: ServerRepository) : ViewModel() {
    val addressState = TextFieldState()
    val usernameState = TextFieldState()
    val passwordState = TextFieldState()
    val nameState = TextFieldState()

    private val session = MutableStateFlow(AddServerUiState())

    // Holds the credentials between the two steps, so it stays out of the UI state.
    private var validated: ValidatedServer? = null

    private val filled = snapshotFlow {
        Filled(
            address = addressState.text.isNotBlank(),
            username = usernameState.text.isNotBlank(),
            password = passwordState.text.isNotEmpty(),
            name = nameState.text.isNotBlank()
        )
    }

    val uiState: StateFlow<AddServerUiState> = combine(session, filled) { state, filled ->
        state.copy(
            canSubmit = when (state.step) {
                AddServerStep.Credentials -> filled.address && filled.username && filled.password
                AddServerStep.Naming -> filled.name
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AddServerUiState())

    init {
        // Editing a field clears the error attached to it.
        // Errors not tied to a field (network, certificate...) are cleared by editing any field.
        clearErrorOnEdit(addressState, DomainError.InvalidUrl)
        clearErrorOnEdit(usernameState, DomainError.Unauthorized)
        clearErrorOnEdit(passwordState, DomainError.Unauthorized)
        clearErrorOnEdit(nameState, DomainError.InvalidConfig)
    }

    fun onAction(action: AddServerAction) {
        when (action) {
            AddServerAction.Connect -> connect()
            AddServerAction.ConfirmCleartext -> {
                session.update { it.copy(showCleartextDialog = false) }
                validate()
            }
            AddServerAction.DismissCleartext -> session.update { it.copy(showCleartextDialog = false) }
            AddServerAction.Save -> save()
            AddServerAction.Back -> back()
            AddServerAction.ConnectedConsumed -> session.update { it.copy(connected = false) }
            AddServerAction.SavedConsumed -> session.update { it.copy(saved = false) }
        }
    }

    private fun connect() {
        val state = session.value
        if (state.isBusy || state.step != AddServerStep.Credentials) return
        // The consent check runs off the main thread, so the screen is busy until it answers.
        session.update { it.copy(isBusy = true, error = null) }
        val address = addressState.text.toString()
        viewModelScope.launch {
            if (repository.needsCleartextConsent(address)) {
                session.update { it.copy(isBusy = false, showCleartextDialog = true) }
            } else {
                runValidation()
            }
        }
    }

    private fun validate() {
        if (session.value.isBusy) return
        session.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch { runValidation() }
    }

    private suspend fun runValidation() {
        val result = repository.validate(
            baseUrl = addressState.text.toString(),
            username = usernameState.text.toString(),
            password = passwordState.text.toString()
        )
        when (result) {
            is AppResult.Success -> {
                val server = result.value
                validated = server
                nameState.setTextAndPlaceCursorAtEnd(server.info.serverType.orEmpty().capitalized())
                session.update {
                    it.copy(
                        step = AddServerStep.Naming,
                        isBusy = false,
                        connected = true,
                        connectedServer = connectedLabel(server)
                    )
                }
            }
            is AppResult.Failure -> session.update { it.copy(isBusy = false, error = result.error) }
        }
    }

    private fun save() {
        val server = validated
        val state = session.value
        if (state.isBusy || state.step != AddServerStep.Naming || server == null) return
        val name = nameState.text.trim().toString()
        if (name.isEmpty()) {
            session.update { it.copy(error = DomainError.InvalidConfig) }
            return
        }
        session.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.addServer(server, name)) {
                is AppResult.Success -> {
                    validated = null
                    passwordState.setTextAndPlaceCursorAtEnd("")
                    session.update { it.copy(isBusy = false, saved = true) }
                }
                is AppResult.Failure -> session.update { it.copy(isBusy = false, error = result.error) }
            }
        }
    }

    private fun back() {
        val state = session.value
        if (state.isBusy || state.step != AddServerStep.Naming) return
        validated = null
        nameState.setTextAndPlaceCursorAtEnd("")
        session.update { it.copy(step = AddServerStep.Credentials, error = null, connectedServer = null) }
    }

    private fun clearErrorOnEdit(field: TextFieldState, ownError: DomainError) {
        viewModelScope.launch {
            snapshotFlow { field.text.toString() }.drop(1).collect {
                session.update { state ->
                    val error = state.error
                    val clears = error != null && (error == ownError || error !in fieldErrors)
                    if (clears) state.copy(error = null) else state
                }
            }
        }
    }

    private fun connectedLabel(server: ValidatedServer): String? {
        val type = server.info.serverType?.capitalized()?.takeIf { it.isNotBlank() } ?: return null
        return listOfNotNull(type, server.info.serverVersion?.takeIf { it.isNotBlank() }).joinToString(" ")
    }

    private fun String.capitalized(): String = replaceFirstChar { it.uppercase() }

    private data class Filled(val address: Boolean, val username: Boolean, val password: Boolean, val name: Boolean)
}
