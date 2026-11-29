package party.maigo.music.feature.favorites

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.MenuTarget

/** The chips of the tab. */
enum class FavoritesTab { Tracks, Albums, Artists }

/** An open « … » menu: its [target] (kept current while it shows), the [subtitle] under the name and the [artists]. */
@Immutable
data class FavoritesMenuUi(
    val target: MenuTarget,
    val subtitle: String,
    val artists: ImmutableList<MaigoMenuArtist> = persistentListOf()
)

/** A favorite track. [artist] is empty when the server has none; [favorite] is `Pending` while the star waits. */
@Immutable
data class FavoriteTrackUi(
    val key: String,
    val title: String,
    val artist: String,
    val durationText: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val favorite: MaigoFavoriteState,
    val menu: FavoritesMenuUi
)

/** A favorite album. */
@Immutable
data class FavoriteAlbumUi(
    val key: String,
    val id: String,
    val name: String,
    val artist: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: FavoritesMenuUi
)

/** A favorite artist. */
@Immutable
data class FavoriteArtistUi(
    val key: String,
    val id: String,
    val name: String,
    val albumCount: Int,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: FavoritesMenuUi
)

/** How many favorites of the shown kind there are and their total length ([durationMs] is 0 for artists). */
@Immutable
data class FavoritesMetaUi(val count: Int, val durationMs: Long)

/** What the body of the tab shows under the chips. */
@Immutable
sealed interface FavoritesContent {
    /** The cache is being read, or the first refresh of an empty cache runs. */
    @Immutable
    data object Loading : FavoritesContent

    @Immutable
    data class Tracks(val rows: ImmutableList<FavoriteTrackUi>, val meta: FavoritesMetaUi) : FavoritesContent

    @Immutable
    data class Albums(val rows: ImmutableList<FavoriteAlbumUi>, val meta: FavoritesMetaUi) : FavoritesContent

    @Immutable
    data class Artists(val rows: ImmutableList<FavoriteArtistUi>, val meta: FavoritesMetaUi) : FavoritesContent

    /** The refresh succeeded and the shown kind has no favorite. */
    @Immutable
    data object Empty : FavoritesContent

    /** Nothing cached and the device has no connection. */
    @Immutable
    data object NoConnectionEmpty : FavoritesContent

    /** Nothing cached and the server does not answer while a connection exists. */
    @Immutable
    data object ServerUnreachableEmpty : FavoritesContent

    /** Nothing cached and the refresh failed for another reason. */
    @Immutable
    data object LoadFailed : FavoritesContent
}

/**
 * The favorites tab. [isRefreshing] is the pull indicator (a pull sets it), [showRefreshError] the notification
 * over the content.
 */
@Immutable
data class FavoritesUiState(
    val tab: FavoritesTab = FavoritesTab.Tracks,
    val sort: FavoritesSort = FavoritesSort.Default,
    val content: FavoritesContent = FavoritesContent.Loading,
    val isRefreshing: Boolean = false,
    val showRefreshError: Boolean = false,
    val menu: FavoritesMenuUi? = null
)

/** What the favorites screen asks of its view model. */
sealed interface FavoritesAction {
    /** The screen starts, first time or back from the background: a silent refresh, free when the cache is fresh. */
    data object Opened : FavoritesAction

    /** Pull to refresh: always asks the server. */
    data object Refresh : FavoritesAction

    /** « Retry » on the notification or an empty state: always asks the server. */
    data object Retry : FavoritesAction

    /** The cross of the notification, or its own closing. */
    data object DismissError : FavoritesAction

    data class SelectTab(val tab: FavoritesTab) : FavoritesAction

    data class SelectSort(val sort: FavoritesSort) : FavoritesAction

    data class OpenMenu(val menu: FavoritesMenuUi) : FavoritesAction

    data object CloseMenu : FavoritesAction

    data object MenuToggleFavorite : FavoritesAction

    data object MenuTogglePin : FavoritesAction
}
