package party.maigo.music

import androidx.compose.runtime.Composable
import party.maigo.music.core.designsystem.component.MaigoStartupLoader
import party.maigo.music.navigation.MaigoNavHost
import party.maigo.music.startup.StartupFailureScreen
import party.maigo.music.startup.StartupState

/** Root content: the startup loader, the failure screen, or the navigation once the data is open. */
@Composable
fun MaigoApp(state: StartupState, onRetry: () -> Unit, onReset: () -> Unit) {
    when (state) {
        StartupState.Loading -> MaigoStartupLoader()
        is StartupState.Failed -> StartupFailureScreen(state = state, onRetry = onRetry, onReset = onReset)
        // One branch for both, so the host survives the switch from NeedsServer to Ready after a save.
        StartupState.NeedsServer, is StartupState.Ready -> MaigoNavHost(startAtHome = state is StartupState.Ready)
    }
}
