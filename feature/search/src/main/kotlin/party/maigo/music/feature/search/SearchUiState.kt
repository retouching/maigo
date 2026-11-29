package party.maigo.music.feature.search

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchSort

/** An open « … » menu: its [target] (kept current while it shows), the [subtitle] under the name and the [artists]. */
@Immutable
data class SearchMenuUi(
    val target: MenuTarget,
    val subtitle: String,
    val artists: ImmutableList<MaigoMenuArtist> = persistentListOf()
)

/** A track result. [artist] is empty when the server has none. */
@Immutable
data class SearchTrackUi(
    val key: String,
    val title: String,
    val artist: String,
    val durationText: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: SearchMenuUi
)

/** An artist result. */
@Immutable
data class SearchArtistUi(
    val key: String,
    val id: String,
    val name: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: SearchMenuUi
)

/** An album result; the screen words « Album, artist » or « artist, year » from [artist] and [year]. */
@Immutable
data class SearchAlbumUi(
    val key: String,
    val id: String,
    val name: String,
    val artist: String,
    val year: Int?,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: SearchMenuUi
)

/**
 * The results the screen shows, already filtered and sorted. Under the « All » chip each kind holds a few rows
 * only, and [moreTracks], [moreArtists] and [moreAlbums] tell that « See all » has rows to reveal.
 */
@Immutable
data class SearchResultsUi(
    val tracks: ImmutableList<SearchTrackUi> = persistentListOf(),
    val artists: ImmutableList<SearchArtistUi> = persistentListOf(),
    val albums: ImmutableList<SearchAlbumUi> = persistentListOf(),
    val moreTracks: Boolean = false,
    val moreArtists: Boolean = false,
    val moreAlbums: Boolean = false
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty()
}

/**
 * The search tab. [query] is what the field holds; [querySetKey] grows each time the view model sets the query itself
 * (a recent search), so the field copies it then and only then. Blank [query]: the recent searches show alone.
 * [results] is null until the first answer, and keeps the previous query's rows meanwhile. [noResultsFor] is the
 * query the « No results » state names, null when something shows. [busy]: the server is being asked.
 */
@Immutable
data class SearchUiState(
    val query: String = "",
    val querySetKey: Int = 0,
    val filter: SearchFilter = SearchFilter.All,
    val sort: SearchSort = SearchSort.Relevance,
    val recents: ImmutableList<String> = persistentListOf(),
    val results: SearchResultsUi? = null,
    val noResultsFor: String? = null,
    val busy: Boolean = false,
    val menu: SearchMenuUi? = null
) {
    val isSearching: Boolean get() = query.isNotBlank()
}

/** What the search screen asks of its view model. */
sealed interface SearchAction {
    /** The field's text changed. */
    data class QueryChanged(val text: String) : SearchAction

    /** The keyboard action, or a result opened: the query is kept as a recent search. */
    data object Submit : SearchAction

    /** A recent search tapped: it fills the field and counts as validated. */
    data class SelectRecent(val query: String) : SearchAction

    data class DeleteRecent(val query: String) : SearchAction

    data object ClearRecents : SearchAction

    data class SelectFilter(val filter: SearchFilter) : SearchAction

    data class SelectSort(val sort: SearchSort) : SearchAction

    data class OpenMenu(val menu: SearchMenuUi) : SearchAction

    data object CloseMenu : SearchAction

    data object MenuToggleFavorite : SearchAction

    data object MenuTogglePin : SearchAction
}
