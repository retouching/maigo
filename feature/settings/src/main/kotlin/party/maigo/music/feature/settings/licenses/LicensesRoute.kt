package party.maigo.music.feature.settings.licenses

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The open source licenses list; [onOpen] receives the id of the entry tapped. */
@Composable
fun LicensesRoute(onBack: () -> Unit, onOpen: (String) -> Unit, viewModel: LicensesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LicensesScreen(state = state, onBack = onBack, onOpen = onOpen)
}

/** The full text of one license entry. */
@Composable
fun LicenseTextRoute(onBack: () -> Unit, viewModel: LicenseTextViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LicenseTextScreen(state = state, onBack = onBack)
}
