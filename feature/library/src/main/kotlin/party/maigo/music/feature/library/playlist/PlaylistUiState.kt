package party.maigo.music.feature.library.playlist

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState

/**
 * A track row: its 40dp [cover], its [artists] (null when the track has none to name), the pre-formatted
 * [durationText], the heart and the [menu] its « … » opens. A track can sit twice in a playlist, so [key] holds the
 * occurrence besides the id.
 */
@Immutable
data class PlaylistRowUi(
    val key: String,
    val id: String,
    val title: String,
    val artists: String?,
    val durationText: String,
    val favorite: MaigoFavoriteState,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: DetailMenuUi
)

/**
 * The playlist page once mapped: the [art] (the server's cover, else the mosaic of the first covers), the [owner]
 * under the name (null when unknown), the [meta] line « 32 titres, 2 h 04 », the [rows] and the playlist [menu].
 */
@Immutable
data class PlaylistUi(
    val id: String,
    val title: String,
    val owner: String?,
    val art: MaigoDetailArt,
    val meta: DetailMeta,
    val rows: ImmutableList<PlaylistRowUi>,
    val menu: DetailMenuUi
)

/** The playlist page: its [page] state and the open « … » [menu], null when none. */
@Immutable
data class PlaylistUiState(val page: DetailPageState<PlaylistUi> = DetailPageState(), val menu: DetailMenuUi? = null)

/** What the playlist page asks of its view model. Taps on a track do nothing until playback exists. */
sealed interface PlaylistAction {
    /** Loading: start of the screen, pull, retry, closing of the notification. */
    data class Page(val action: DetailPageAction) : PlaylistAction

    /** The « … » of the action row or of a track. */
    data class OpenMenu(val menu: DetailMenuUi) : PlaylistAction

    data object CloseMenu : PlaylistAction

    /** The star entry of an open track menu (a playlist itself is never starred). */
    data object MenuToggleFavorite : PlaylistAction

    /** The pin entry of the open playlist menu. */
    data object MenuTogglePin : PlaylistAction
}
