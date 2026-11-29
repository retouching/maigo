package party.maigo.music.feature.home

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget

/**
 * Morning 5:00 to 11:59, Afternoon 12:00 to 17:59, Evening 18:00 to 4:59. English has three forms; French reads
 * « Bonjour » for the first two and « Bonsoir » for the last.
 */
enum class HomeGreeting { Morning, Afternoon, Evening }

/** The filter chips: [All] shows every section, the others keep what concerns them. */
enum class HomeFilter { All, Albums, Playlists, Artists }

/**
 * One tile of the grid. [key] is the stable lazy-list key. The grid holds the quick-access tiles, or the category
 * tiles ([Random], [Genre]) on an account with no favorite and no playlist.
 */
@Immutable
sealed interface HomeTileUi {
    val key: String

    @Immutable
    data object Favorites : HomeTileUi {
        override val key: String = "tile-favorites"
    }

    /** A playlist or album tile; its [menu] is the target of the long press and tells which page it opens. */
    @Immutable
    data class Media(
        override val key: String,
        val title: String,
        val cover: CoverArt?,
        val placeholder: CoverPlaceholder,
        val menu: MenuTarget
    ) : HomeTileUi

    /** « Au hasard » of a new account: it scrolls to the random section. */
    @Immutable
    data object Random : HomeTileUi {
        override val key: String = "category-random"
    }

    /** A main genre of a new account. The [placeholder] is stable for the genre and computed by the mapper. */
    @Immutable
    data class Genre(override val key: String, val name: String, val placeholder: CoverPlaceholder) : HomeTileUi
}

/** One card of a horizontal album row. [menu] is the target of the long press; its id is the album's. */
@Immutable
data class HomeAlbumUi(
    val key: String,
    val title: String,
    val subtitle: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: MenuTarget.Album
)

/** One round card of the artists row. */
@Immutable
data class HomeArtistUi(
    val key: String,
    val name: String,
    val cover: CoverArt?,
    val placeholder: CoverPlaceholder,
    val menu: MenuTarget.Artist
)

/** One card of the decades row: [year] is the title (« Années 2020 »), [decade] the filter it opens. */
@Immutable
data class HomeDecadeUi(val key: String, val year: Int, val decade: Decade, val placeholder: CoverPlaceholder)

/** The albums of one main genre, with the name that « Tout voir » opens the library on. */
@Immutable
data class HomeGenreRowUi(val name: String, val albums: ImmutableList<HomeAlbumUi>)

/** What the body of the home shows. */
@Immutable
sealed interface HomeUiContent {
    /** Empty cache while the first refresh runs: skeleton blocks. */
    @Immutable
    data object Loading : HomeUiContent

    /** The sections in screen order; an empty list is a section that is not shown. */
    @Immutable
    data class Loaded(
        /** The grid tiles, two per row; the mapper chunks them so composition does not. */
        val tileRows: ImmutableList<ImmutableList<HomeTileUi>>,
        val recent: ImmutableList<HomeAlbumUi>,
        val frequent: ImmutableList<HomeAlbumUi>,
        val newest: ImmutableList<HomeAlbumUi>,
        val random: ImmutableList<HomeAlbumUi>,
        val artists: ImmutableList<HomeArtistUi>,
        val decades: ImmutableList<HomeDecadeUi>,
        val genreRows: ImmutableList<HomeGenreRowUi>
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

/** The item menu that is open, kept up to date (star, pin) while it shows. */
@Immutable
data class HomeMenuUi(val target: MenuTarget)

/**
 * [isRefreshing] is the pull-to-refresh indicator: only a pull sets it, the silent refresh on open does not.
 * [showRefreshError] is the notification that slides in from the top. [filter] is the selected chip, [menu] the
 * open item menu (null when none). [filters] are the chips shown: a chip whose filter would show nothing is
 * hidden, [filter] is [HomeFilter.All] when the selected chip is not among them.
 */
@Immutable
data class HomeUiState(
    val greeting: HomeGreeting,
    val username: String,
    val content: HomeUiContent,
    val isRefreshing: Boolean,
    val showRefreshError: Boolean,
    val filter: HomeFilter = HomeFilter.All,
    val filters: ImmutableList<HomeFilter> = HomeFilter.entries.toImmutableList(),
    val menu: HomeMenuUi? = null
)
