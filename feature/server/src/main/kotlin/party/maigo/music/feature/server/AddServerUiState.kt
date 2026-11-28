package party.maigo.music.feature.server

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.DomainError

enum class AddServerStep { Credentials, Naming }

/**
 * Everything the screen draws except the text fields, which live in the ViewModel as `TextFieldState`s.
 * [connected] is a one-shot event set on each successful connection check (consumed by the route, which tells
 * the password manager). [connectedServer] is the server identity reported by the connection check, never a secret.
 */
@Immutable
data class AddServerUiState(
    val step: AddServerStep = AddServerStep.Credentials,
    val isBusy: Boolean = false,
    val canSubmit: Boolean = false,
    val error: DomainError? = null,
    val showCleartextDialog: Boolean = false,
    val connectedServer: String? = null,
    val saved: Boolean = false,
    val connected: Boolean = false
) {
    /** Credential errors mark the username and password rows. */
    val credentialsInError: Boolean
        get() = step == AddServerStep.Credentials && error == DomainError.Unauthorized

    val addressInError: Boolean
        get() = step == AddServerStep.Credentials && error == DomainError.InvalidUrl

    val nameInError: Boolean
        get() = step == AddServerStep.Naming && error == DomainError.InvalidConfig

    /** Errors tied to no field go in the alert above the card. */
    val alertError: DomainError?
        get() = error.takeUnless { credentialsInError || addressInError || nameInError }
}
