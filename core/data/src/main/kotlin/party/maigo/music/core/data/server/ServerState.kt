package party.maigo.music.core.data.server

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server

/** What the app knows about its current server. */
@Immutable
sealed interface ServerState {
    data object Loading : ServerState

    data object None : ServerState

    data class Present(val server: Server) : ServerState

    /** Ends the flow: a retry must collect `observeCurrentServer()` again. */
    data class Failed(val error: DomainError) : ServerState
}
