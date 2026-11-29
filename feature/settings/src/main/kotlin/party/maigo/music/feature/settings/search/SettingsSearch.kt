package party.maigo.music.feature.settings.search

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.common.text.SearchNormalizer

/** A settings row as the search sees it: its id, its label and section title in the current language, its icon. */
@Immutable
data class SearchableSetting(val id: String, val label: String, val section: String, val icon: ImageVector)

/**
 * The settings whose label holds every word of [query], in page order. Label and query are compared in their search
 * form ([SearchNormalizer]: case, accents and width ignored), so « VER » finds « Type et version » and « Version », and
 * « donnees » finds « Données ». A blank query finds nothing.
 */
fun searchSettings(settings: List<SearchableSetting>, query: String): List<SearchableSetting> {
    val words = SearchNormalizer.normalize(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return settings.filter { setting ->
        val label = SearchNormalizer.normalize(setting.label)
        words.all { it in label }
    }
}

/**
 * The settings search. [query] is the trimmed text, [results] its matches. [noResult] is set only once a non-blank
 * query found nothing: an empty field shows nothing at all.
 */
@Immutable
data class SettingsSearchUiState(
    val query: String = "",
    val results: ImmutableList<SearchableSetting> = persistentListOf()
) {
    val noResult: Boolean get() = query.isNotBlank() && results.isEmpty()
}

sealed interface SettingsSearchAction {
    /** The searchable rows in the current language, sent by the screen (labels are resources). */
    data class SettingsChanged(val settings: ImmutableList<SearchableSetting>) : SettingsSearchAction

    data class QueryChanged(val text: String) : SettingsSearchAction
}
