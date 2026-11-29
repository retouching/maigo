package party.maigo.music.feature.settings.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import party.maigo.music.core.common.DispatcherProvider

/** Matches the query against the labels of every section, off the main thread. The query is never logged. */
@HiltViewModel
class SettingsSearchViewModel @Inject constructor(dispatchers: DispatcherProvider) : ViewModel() {
    private val settings = MutableStateFlow<ImmutableList<SearchableSetting>>(persistentListOf())
    private val query = MutableStateFlow("")

    val uiState: StateFlow<SettingsSearchUiState> = combine(settings, query) { settings, query ->
        val trimmed = query.trim()
        SettingsSearchUiState(trimmed, searchSettings(settings, trimmed).toImmutableList())
    }
        .flowOn(dispatchers.default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsSearchUiState())

    fun onAction(action: SettingsSearchAction) {
        when (action) {
            is SettingsSearchAction.SettingsChanged -> settings.value = action.settings
            is SettingsSearchAction.QueryChanged -> query.value = action.text
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
