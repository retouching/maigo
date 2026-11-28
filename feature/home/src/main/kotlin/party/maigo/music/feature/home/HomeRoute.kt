package party.maigo.music.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * [onSignedOut] runs once when the server rejected the credentials and was forgotten, with the address and the
 * username it had.
 */
@Composable
fun HomeRoute(onSignedOut: (address: String, username: String) -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnSignedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.SignedOut -> currentOnSignedOut(event.address, event.username)
            }
        }
    }
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(HomeAction.Opened)
        onStopOrDispose {}
    }
    HomeScreen(state = state, onAction = viewModel::onAction)
}
