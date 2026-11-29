package party.maigo.music.feature.settings.licenses

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import party.maigo.music.feature.settings.navigation.LicenseDestination

/** The licenses list: the libraries of the build report, read once off the main thread. */
@HiltViewModel
class LicensesViewModel @Inject constructor(catalog: LicenseSource) : ViewModel() {
    private val state = MutableStateFlow(LicensesUiState())
    val uiState: StateFlow<LicensesUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val rows = catalog.libraries().map { library ->
                LibraryRowUi(library.id, library.name, library.licenses.joinToString(", ") { it.name })
            }
            state.value = LicensesUiState(rows.toImmutableList())
        }
    }
}

/**
 * The full text of one entry ([LicenseDestination.id], read from the saved state). A library shows its name, its
 * coordinates and its own notice when bundled, else the text of each license (its name and address when the text
 * is not bundled); a font or the icons their bundled license; a logo its notice.
 */
@HiltViewModel
class LicenseTextViewModel @Inject constructor(savedStateHandle: SavedStateHandle, private val catalog: LicenseSource) :
    ViewModel() {
    private val state = MutableStateFlow(LicenseTextUiState())
    val uiState: StateFlow<LicenseTextUiState> = state.asStateFlow()

    init {
        val id = savedStateHandle.get<String>(ID_KEY).orEmpty()
        viewModelScope.launch { state.value = load(id) }
    }

    private suspend fun load(id: String): LicenseTextUiState {
        val notice = Notices.of(id)
        return if (notice != null) noticeText(notice) else libraryText(id)
    }

    private suspend fun noticeText(notice: Notice): LicenseTextUiState {
        val body = notice.asset?.let { catalog.asset(it) }?.let { UiText.Plain(it) }
            ?: notice.textRes?.let { UiText.Res(it) }
        return LicenseTextUiState(
            loading = false,
            title = UiText.Res(notice.titleRes),
            subtitle = UiText.Res(notice.subtitleRes),
            body = listOfNotNull(body).toImmutableList()
        )
    }

    private suspend fun libraryText(id: String): LicenseTextUiState {
        val library = catalog.library(id) ?: return LicenseTextUiState(loading = false)
        val own = catalog.ownText(library)
        val body = if (own != null) {
            listOf(UiText.Plain(own))
        } else {
            library.licenses.map { license ->
                val text = license.identifier?.let { catalog.spdxText(it) }
                UiText.Plain(text ?: listOfNotNull(license.name.ifBlank { null }, license.url).joinToString("\n"))
            }
        }
        return LicenseTextUiState(
            loading = false,
            title = UiText.Plain(library.name),
            subtitle = UiText.Plain(library.coordinates),
            body = body.toImmutableList()
        )
    }

    private companion object {
        /** The name of [LicenseDestination.id] in the saved state. */
        const val ID_KEY = "id"
    }
}
