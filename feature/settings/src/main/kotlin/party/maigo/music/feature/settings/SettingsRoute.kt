package party.maigo.music.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The settings page: each start of the screen measures the cache again. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLicenses: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(SettingsAction.Opened)
        onStopOrDispose {}
    }
    SettingsScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onOpenLicenses = onOpenLicenses,
        onOpenSourceCode = { openSourceCode(context) }
    )
}

/**
 * Opens the public repository in the browser, only on a tap: nothing is fetched before. Without an app that opens
 * links, nothing happens.
 */
internal fun openSourceCode(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, context.getString(R.string.settings_source_url).toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No browser: the row stays inert.
    }
}
