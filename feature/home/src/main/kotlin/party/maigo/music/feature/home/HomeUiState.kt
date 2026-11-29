package party.maigo.music.feature.home

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt

/**
 * Morning 5:00 to 11:59, Afternoon 12:00 to 17:59, Evening 18:00 to 4:59. English has three forms; French reads
 * « Bonjour » for the first two and « Bonsoir » for the last.
 */
enum class HomeGreeting { Morning, Afternoon, Evening }

/** One tile of the quick-access grid. [key] is the stable lazy-list key. */
@Immutable
sealed interface HomeTileUi {
    val key: String

    @Immutable
    data object Favorites : HomeTileUi {
        override val key: String = "tile-favorites"
    }

    /** A playlist or album tile. The [placeholder] is computed by the mapper, never during composition. */
    @Immutable
    data class Media(
        override val key: String,
        val title: String,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder
    ) : HomeTileUi
}

/** One card of a horizontal album row. */
@Immutable
data class HomeAlbumUi(
    val key: String,
    val title: String,
    val subtitle: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder
)

/** What the body of the home shows. */
@Immutable
sealed interface HomeUiContent {
    /** Empty cache while the first refresh runs: skeleton blocks. */
    @Immutable
    data object Loading : HomeUiContent

    @Immutable
    data class Loaded(
        /** The quick-access tiles, two per row; the mapper chunks them so composition does not. */
        val tileRows: ImmutableList<ImmutableList<HomeTileUi>>,
        val recent: ImmutableList<HomeAlbumUi>,
        val frequent: ImmutableList<HomeAlbumUi>,
        val newest: ImmutableList<HomeAlbumUi>
    ) : HomeUiContent

    /** Empty cache and the device has no connection: nothing was ever saved on the device. */
    @Immutable
    data object NoConnectionEmpty : HomeUiContent

    /** Empty cache and the server does not answer: nothing was ever saved on the device. */
    @Immutable
    data object ServerUnreachableEmpty : HomeUiContent

    /** Empty cache and the refresh failed for a reason that is neither the network nor rejected credentials. */
    @Immutable
    data object LoadFailed : HomeUiContent

    /** The server answered and holds no music. */
    @Immutable
    data object EmptyLibrary : HomeUiContent
}

/**
 * [isRefreshing] is the pull-to-refresh indicator: only a pull sets it, the silent refresh on open does not.
 * [showRefreshError] is the closable line under the title.
 */
@Immutable
data class HomeUiState(
    val greeting: HomeGreeting,
    val username: String,
    val content: HomeUiContent,
    val isRefreshing: Boolean,
    val showRefreshError: Boolean
)
