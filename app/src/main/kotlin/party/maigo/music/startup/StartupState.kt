package party.maigo.music.startup

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.Server

/** Where the app goes after the splash. */
@Immutable
sealed interface StartupState {
    /** The database is opening: the startup loader stays on screen. */
    data object Loading : StartupState

    /** No server yet: the add-server screen. */
    data object NeedsServer : StartupState

    data class Ready(val server: Server) : StartupState

    /**
     * The local data cannot be opened because of [cause]. [retriedOnce] is true after a retry failed too:
     * only then is the reset offered, and never for a full disk ([canReset]). [busy] is true while a retry
     * or a reset runs.
     */
    data class Failed(val cause: StartupFailure, val retriedOnce: Boolean, val busy: Boolean) : StartupState {
        val canReset: Boolean get() = retriedOnce && cause.canReset
    }
}
