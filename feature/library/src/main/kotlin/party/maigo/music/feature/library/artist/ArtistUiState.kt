package party.maigo.music.feature.library.artist

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState

/** One album card of the artist grid: its [title], its [yearText] (empty without a year) and its cover. */
@Immutable
data class ArtistAlbumUi(
    val id: String,
    val title: String,
    val yearText: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder
)

/** One line of the 2 column grid: [first] and, unless the count is odd, [second]. [key] is the lazy key. */
@Immutable
data class ArtistAlbumRowUi(val key: String, val first: ArtistAlbumUi, val second: ArtistAlbumUi?)

/**
 * The artist page once mapped: the round [art] (the image of the artist's `coverArt`, else the gradient and the
 * silhouette), the [albumCount], the header heart, the grid [rows] (newest album first) and the [menu].
 */
@Immutable
data class ArtistUi(
    val id: String,
    val name: String,
    val albumCount: Int,
    val art: MaigoDetailArt,
    val favorite: MaigoFavoriteState,
    val rows: ImmutableList<ArtistAlbumRowUi>,
    val menu: DetailMenuUi
)

/** The artist page: its [page] state and the open « … » [menu], null when none. */
@Immutable
data class ArtistUiState(val page: DetailPageState<ArtistUi> = DetailPageState(), val menu: DetailMenuUi? = null)

/** What the artist page asks of its view model. Play and shuffle do nothing until playback exists. */
sealed interface ArtistAction {
    /** Loading: start of the screen, pull, retry, closing of the notification. */
    data class Page(val action: DetailPageAction) : ArtistAction

    /** The heart of the action row. */
    data object ToggleFavorite : ArtistAction

    /** The « … » of the action row. */
    data class OpenMenu(val menu: DetailMenuUi) : ArtistAction

    data object CloseMenu : ArtistAction

    /** The star entry of the open menu. */
    data object MenuToggleFavorite : ArtistAction

    /** The pin entry of the open menu. */
    data object MenuTogglePin : ArtistAction
}
