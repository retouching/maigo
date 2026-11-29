package party.maigo.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import party.maigo.music.connectivity.ConnectivityTags
import party.maigo.music.core.designsystem.component.MaigoConnectivityBanner
import party.maigo.music.core.designsystem.component.MaigoConnectivityState
import party.maigo.music.core.designsystem.component.MaigoStartupLoader
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.navigation.MaigoNavHost
import party.maigo.music.startup.StartupFailureScreen
import party.maigo.music.startup.StartupState

/**
 * Root content: the startup loader, the failure screen, or the navigation once the data is open, under the
 * connectivity banner.
 *
 * Insets: the column applies the status bar inset once, above the banner, and `windowInsetsPadding` consumes it.
 * The banner therefore sits right under the status bar, and a screen below that also asks for the status bar
 * inset (the home does) gets none a second time, whether the banner is shown or collapsed. [navigation] is the
 * navigation host; tests replace it.
 */
@Composable
fun MaigoApp(
    state: StartupState,
    connectivity: MaigoConnectivityState,
    onRetry: () -> Unit,
    onReset: () -> Unit,
    navigation: @Composable (startAtHome: Boolean) -> Unit = { MaigoNavHost(startAtHome = it) }
) {
    when (state) {
        StartupState.Loading -> MaigoStartupLoader()
        is StartupState.Failed -> StartupFailureScreen(state = state, onRetry = onRetry, onReset = onReset)
        // One branch for both, so the host survives the switch from NeedsServer to Ready after a save.
        StartupState.NeedsServer, is StartupState.Ready -> Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaigoTheme.colors.background)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            MaigoConnectivityBanner(
                state = connectivity,
                modifier = Modifier.testTag(ConnectivityTags.BANNER),
                noConnectionText = stringResource(R.string.connectivity_offline),
                serverUnreachableText = stringResource(R.string.connectivity_server_unreachable),
                backOnlineText = stringResource(R.string.connectivity_back_online),
                serverBackOnlineText = stringResource(R.string.connectivity_server_back_online)
            )
            navigation(state is StartupState.Ready)
        }
    }
}
