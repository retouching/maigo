package party.maigo.music.core.data.connectivity

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import party.maigo.music.core.model.DomainError

/**
 * Whether the last server call reached the server. A network with Internet says nothing about the server (LAN,
 * VPN, a server that is down), so the calls tell: only a failure to get an answer ([isNetworkFailure]:
 * [DomainError.Unreachable], [DomainError.NetworkUnavailable], [DomainError.Timeout]) marks the server unreachable,
 * and any success clears it. An answer that is an error (rejected credentials, 403, 500) proves the server answers
 * and changes nothing.
 */
@Singleton
class ServerReachability @Inject constructor() {
    private val state = MutableStateFlow(false)

    val unreachable: StateFlow<Boolean> = state.asStateFlow()

    fun reportFailure(error: DomainError) {
        if (isNetworkFailure(error)) state.value = true
    }

    fun reportSuccess() {
        state.value = false
    }

    /** Forgets the state, when the server it described is gone. */
    fun clear() {
        state.value = false
    }

    companion object {
        /** True for the errors that mean the server did not answer. */
        fun isNetworkFailure(error: DomainError): Boolean =
            error == DomainError.Unreachable || error == DomainError.NetworkUnavailable || error == DomainError.Timeout
    }
}
