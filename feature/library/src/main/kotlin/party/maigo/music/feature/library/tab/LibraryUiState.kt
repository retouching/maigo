package party.maigo.music.feature.library.tab

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.feature.library.detail.DetailMenuUi

/** The line under the name in a « … » menu, worded by the screen when it needs a plural or a label. */
@Immutable
sealed interface LibraryMenuSubtitle {
    /** A text from the server (the album artist, the track artists), shown as is. */
    @Immutable
    data class Text(val value: String) : LibraryMenuSubtitle

    /** « 4 albums » (an artist row). */
    @Immutable
    data class Albums(val count: Int) : LibraryMenuSubtitle

    /** « alice, 32 tracks » (a playlist row), the owner left out when unknown. */
    @Immutable
    data class Tracks(val count: Int, val owner: String?) : LibraryMenuSubtitle

    /** « Artist », for a pinned artist (its album count is not kept with the pin). */
    @Immutable
    data object ArtistLabel : LibraryMenuSubtitle

    /** « Playlist », for a pinned playlist. */
    @Immutable
    data object PlaylistLabel : LibraryMenuSubtitle
}

/** A « … » menu of the library: the shared detail [menu] and its [subtitle]. */
@Immutable
data class LibraryMenuUi(val menu: DetailMenuUi, val subtitle: LibraryMenuSubtitle)

/** One row of the paged list, mapped off the main thread. [key] is the lazy key (`album-<id>`…). */
@Immutable
sealed interface LibraryRowUi {
    val key: String
    val id: String
    val menu: LibraryMenuUi

    /** An album: grid card (title, artist) or list row (title, « artist, year »). */
    @Immutable
    data class Album(
        override val key: String,
        override val id: String,
        val title: String,
        val artist: String,
        val listSubtitle: String,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder,
        override val menu: LibraryMenuUi
    ) : LibraryRowUi

    /** An artist: round cover, name, « N albums ». */
    @Immutable
    data class Artist(
        override val key: String,
        override val id: String,
        val name: String,
        val albumCount: Int,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder,
        override val menu: LibraryMenuUi
    ) : LibraryRowUi

    /** A playlist: cover or gradient, « N tracks, owner ». */
    @Immutable
    data class Playlist(
        override val key: String,
        override val id: String,
        val name: String,
        val songCount: Int,
        val owner: String?,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder,
        override val menu: LibraryMenuUi
    ) : LibraryRowUi

    /** A track: title, artists, duration, heart. A tap does nothing until playback exists. */
    @Immutable
    data class Track(
        override val key: String,
        override val id: String,
        val title: String,
        val artists: String?,
        val durationText: String,
        val favorite: MaigoFavoriteState,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder,
        override val menu: LibraryMenuUi
    ) : LibraryRowUi
}

/** One pinned tile (48dp high, 156dp wide). [key] is `pin-<kind>-<id>`. */
@Immutable
data class PinTileUi(
    val key: String,
    val kind: PinKind,
    val id: String,
    val title: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: LibraryMenuUi
)

/** A chip of the filter sheet. */
@Immutable
data class LibraryChoice<out T>(val value: T, val selected: Boolean)

/**
 * The filter sheet of the current tab: the favorites switch, the decades ([decades] empty when the tab has no year
 * filter; the exact decade set by the home comes last) and the genres from Room, the chosen ones first when Room
 * does not know them.
 */
@Immutable
data class LibraryFilterSheetUi(
    val favoritesOnly: Boolean = false,
    val decades: ImmutableList<LibraryChoice<Decade>> = persistentListOf(),
    val genres: ImmutableList<LibraryChoice<String>> = persistentListOf()
)

/**
 * What the screen shows around the list. [ready]: the list state was read once. [loadingBar]: the source is still
 * loading in the background and shows in arrival order (online only). [complete]: every part loaded to its end.
 * [backgroundFailed]: that background loading stopped on an error (the notification shows while online).
 * [offlineCount]: the « N … saved on the device » footer, null when it does not show.
 */
@Immutable
data class LibraryListUi(
    val ready: Boolean = false,
    val loadingBar: Boolean = false,
    val complete: Boolean = false,
    val backgroundFailed: Boolean = false,
    val offlineCount: Int? = null
)

/**
 * The library tab. [filters] are those the [tab] offers (the « Filters » pill counts them), [sorts] the sorts it
 * offers. [retryKey] grows each time the connection comes back: the screen then retries the list where it stopped.
 * [staleKey] grows when the screen starts again on a list over 15 minutes old: the screen then refreshes it.
 * [showRefreshError] is the error notification over the list, while online.
 */
@Immutable
data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.Albums,
    val sort: LibrarySort = LibrarySort.Default,
    val sorts: ImmutableList<LibrarySort> = LibraryTab.Albums.sorts.toImmutableList(),
    val viewMode: LibraryViewMode = LibraryViewMode.Grid,
    val filters: LibraryFilters = LibraryFilters.None,
    val sheet: LibraryFilterSheetUi = LibraryFilterSheetUi(),
    val pins: ImmutableList<PinTileUi> = persistentListOf(),
    val emptyLibrary: Boolean = false,
    val connection: ConnectivityState = ConnectivityState.Online,
    val list: LibraryListUi = LibraryListUi(),
    val showRefreshError: Boolean = false,
    val retryKey: Int = 0,
    val staleKey: Int = 0,
    val menu: LibraryMenuUi? = null
) {
    /** The Playlists tab has nothing to filter (Subsonic playlists have no star, year or genre). */
    val offersFilters: Boolean get() = tab != LibraryTab.Playlists

    /** The grid exists for the albums only. */
    val grid: Boolean get() = tab == LibraryTab.Albums && viewMode == LibraryViewMode.Grid
}

/** What the library tab asks of its view model. */
sealed interface LibraryAction {
    /** The screen starts: refresh the genres of the filter sheet when stale. */
    data object Opened : LibraryAction

    /** Pull to refresh: the screen refreshes the list itself; the genres are asked again. */
    data object Refresh : LibraryAction

    data class SelectTab(val tab: LibraryTab) : LibraryAction

    data class SelectSort(val sort: LibrarySort) : LibraryAction

    /** The list / grid switch of the albums. */
    data object ToggleViewMode : LibraryAction

    data class SetFavoritesOnly(val on: Boolean) : LibraryAction

    data class ToggleDecade(val decade: Decade) : LibraryAction

    data class ToggleGenre(val genre: String) : LibraryAction

    /** « Clear » in the sheet, « Clear filters » under « No results ». */
    data object ClearFilters : LibraryAction

    /** A page of the list failed to load ([cause] is the `LoadState.Error` error). */
    data class LoadFailed(val cause: Throwable) : LibraryAction

    /** « Retry » of the notification: the background loading of the list starts again (the screen retries pages). */
    data object Retry : LibraryAction

    /** The cross of the notification, or its own closing. */
    data object DismissError : LibraryAction

    data class OpenMenu(val menu: LibraryMenuUi) : LibraryAction

    data object CloseMenu : LibraryAction

    data object MenuToggleFavorite : LibraryAction

    data object MenuTogglePin : LibraryAction
}
