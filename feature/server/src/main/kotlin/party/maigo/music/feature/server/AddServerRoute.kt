package party.maigo.music.feature.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AddServerRoute(onServerSaved: () -> Unit, viewModel: AddServerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnServerSaved by rememberUpdatedState(onServerSaved)

    LaunchedEffect(state.saved) {
        if (state.saved) {
            currentOnServerSaved()
            viewModel.onAction(AddServerAction.SavedConsumed)
        }
    }

    AddServerScreen(
        state = state,
        addressState = viewModel.addressState,
        usernameState = viewModel.usernameState,
        passwordState = viewModel.passwordState,
        nameState = viewModel.nameState,
        onAction = viewModel::onAction
    )
}
