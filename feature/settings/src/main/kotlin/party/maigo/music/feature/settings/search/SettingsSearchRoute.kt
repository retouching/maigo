package party.maigo.music.feature.settings.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The settings search; [onOpenSetting] receives the id of the row tapped. */
@Composable
fun SettingsSearchRoute(
    onBack: () -> Unit,
    onOpenSetting: (String) -> Unit,
    viewModel: SettingsSearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsSearchScreen(state = state, onAction = viewModel::onAction, onBack = onBack, onOpenSetting = onOpenSetting)
}
