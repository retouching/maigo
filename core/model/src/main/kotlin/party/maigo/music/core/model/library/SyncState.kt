package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.DomainError

/** Progress of the library sync. Carries no catalog data. */
@Immutable
sealed interface SyncState {
    data object Idle : SyncState

    /** [count] is the number of rows written in the current [phase]. Subsonic gives no total. */
    data class Running(val phase: SyncPhase, val count: Int) : SyncState

    data class Failed(val error: DomainError, val firstSync: Boolean) : SyncState
}
