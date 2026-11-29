package party.maigo.music.feature.library.album

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.detail.DetailPageState

/** One item of the track list: a « Disque N » header (several discs only) or a track. [key] is the lazy key. */
@Immutable
sealed interface AlbumRowUi {
    val key: String

    @Immutable
    data class Disc(val number: Int) : AlbumRowUi {
        override val key: String = "disc-$number"
    }

    /**
     * A track row: its [number] on its disc, [artists] only when they differ from the album's, the pre-formatted
     * [durationText], the heart, and the [menu] its « … » opens.
     */
    @Immutable
    data class Track(
        override val key: String,
        val id: String,
        val number: Int,
        val title: String,
        val artists: String?,
        val durationText: String,
        val favorite: MaigoFavoriteState,
        val menu: DetailMenuUi
    ) : AlbumRowUi
}

/**
 * The album page once mapped: the header ([artistName] links to [artistId] when there is one; the [placeholder]
 * gradient is computed by the mapper), the [meta] line « 2024, 12 titres, 52 min » (the footer is the same without
 * the year), the header heart, the [rows] and the album [menu].
 */
@Immutable
data class AlbumUi(
    val id: String,
    val title: String,
    val artistName: String?,
    val artistId: String?,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val meta: DetailMeta,
    val favorite: MaigoFavoriteState,
    val rows: ImmutableList<AlbumRowUi>,
    val menu: DetailMenuUi
)

/** The album page: its [page] state and the open « … » [menu], null when none. */
@Immutable
data class AlbumUiState(val page: DetailPageState<AlbumUi> = DetailPageState(), val menu: DetailMenuUi? = null)

/** What the album page asks of its view model. Taps on a track do nothing until playback exists. */
sealed interface AlbumAction {
    /** Loading: start of the screen, pull, retry, closing of the notification. */
    data class Page(val action: DetailPageAction) : AlbumAction

    /** The heart of the action row. */
    data object ToggleFavorite : AlbumAction

    /** The « … » of the action row or of a track. */
    data class OpenMenu(val menu: DetailMenuUi) : AlbumAction

    data object CloseMenu : AlbumAction

    /** The star entry of the open menu. */
    data object MenuToggleFavorite : AlbumAction

    /** The pin entry of the open menu. */
    data object MenuTogglePin : AlbumAction
}
