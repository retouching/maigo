package party.maigo.music.feature.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import party.maigo.music.feature.server.navigation.AddServerDestination

@Composable
fun AddServerRoute(
    start: AddServerDestination,
    onServerSaved: () -> Unit,
    viewModel: AddServerViewModel = hiltViewModel<AddServerViewModel, AddServerViewModel.Factory>(
        creationCallback = { factory -> factory.create(start) }
    )
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val autofillManager = LocalAutofillManager.current
    val currentOnServerSaved by rememberUpdatedState(onServerSaved)

    // Lets the password manager offer to save the login once per successful connection.
    LaunchedEffect(state.connected) {
        if (state.connected) {
            autofillManager?.commit()
            viewModel.onAction(AddServerAction.ConnectedConsumed)
        }
    }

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
