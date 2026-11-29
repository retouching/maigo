package party.maigo.music.feature.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.data.settings.SettingsRepository
import party.maigo.music.core.data.storage.StorageRepository
import party.maigo.music.feature.settings.navigation.SettingsDestination

/**
 * The settings page. The sizes are measured off the main thread by [StorageRepository] on each start of the screen
 * and after a clearing. Signing out goes through [SessionEvents], which erases everything kept for the server and
 * tells the navigation; this screen never navigates on it. A row asked through the `focus` entry of the saved state
 * ([SettingsDestination.focus], or set by the settings search on its way back) is read once (the entry is emptied)
 * and kept in the state until the screen reports it shown ([SettingsAction.FocusShown]), so a page that comes back
 * into composition neither scrolls to it nor lights it again.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    settings: SettingsRepository,
    private val storage: StorageRepository,
    private val session: SessionEvents,
    appInfo: AppInfo
) : ViewModel() {
    private val local =
        MutableStateFlow(SettingsUiState(version = appInfo.versionName, versionCode = appInfo.versionCode))
    private val server = settings.observeServer()
        .map { it?.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private var measure: Job? = null

    val uiState: StateFlow<SettingsUiState> = combine(server, local) { server, local -> local.copy(server = server) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), local.value)

    init {
        viewModelScope.launch {
            savedStateHandle.getStateFlow<String?>(SettingsDestination.FOCUS, null).filterNotNull().collect { id ->
                local.update { it.copy(focus = id, focusKey = it.focusKey + 1) }
                savedStateHandle[SettingsDestination.FOCUS] = null
            }
        }
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            SettingsAction.Opened -> measure()
            SettingsAction.RequestSignOut -> local.update { it.copy(dialog = SettingsDialog.SignOut) }
            SettingsAction.RequestClearCache -> local.update { it.copy(dialog = SettingsDialog.ClearCache) }
            SettingsAction.DismissDialog -> local.update { it.copy(dialog = null) }
            SettingsAction.ConfirmDialog -> confirm()
            SettingsAction.RetryError -> retry()
            SettingsAction.DismissError -> local.update { it.copy(error = null) }
            is SettingsAction.FocusShown -> local.update {
                if (it.focusKey == action.focusKey) it.copy(focus = null) else it
            }
        }
    }

    private fun confirm() {
        val dialog = local.value.dialog
        local.update { it.copy(dialog = null) }
        when (dialog) {
            SettingsDialog.SignOut -> signOut()
            SettingsDialog.ClearCache -> clearCache()
            null -> Unit
        }
    }

    private fun retry() {
        val error = local.value.error
        local.update { it.copy(error = null) }
        when (error) {
            SettingsError.ClearCache -> clearCache()
            SettingsError.SignOut -> signOut()
            null -> Unit
        }
    }

    private fun measure() {
        measure?.cancel()
        measure = viewModelScope.launch {
            val usage = storage.usage()
            local.update {
                it.copy(
                    storage = when (usage) {
                        is AppResult.Success -> StorageUi(usage.value.coversBytes, usage.value.dataBytes)
                        is AppResult.Failure -> StorageUi()
                    }
                )
            }
        }
    }

    private fun clearCache() {
        val serverId = server.value?.id ?: return
        if (local.value.clearing) return
        local.update { it.copy(clearing = true, error = null) }
        viewModelScope.launch {
            val result = storage.clearCache(serverId)
            local.update {
                it.copy(clearing = false, error = if (result is AppResult.Failure) SettingsError.ClearCache else null)
            }
            measure()
        }
    }

    private fun signOut() {
        val serverId = server.value?.id ?: return
        if (local.value.signingOut) return
        local.update { it.copy(signingOut = true, error = null) }
        viewModelScope.launch {
            val result = session.signOut(serverId)
            local.update {
                it.copy(signingOut = false, error = if (result is AppResult.Failure) SettingsError.SignOut else null)
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
