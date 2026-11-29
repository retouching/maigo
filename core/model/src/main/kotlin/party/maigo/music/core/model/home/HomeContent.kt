package party.maigo.music.core.model.home

import androidx.compose.runtime.Immutable

/** The cover art of an item, scoped by server. Its URL is built at display time, never stored. */
@Immutable
data class CoverArt(val serverId: String, val coverArtId: String)

/** One album of a home row. [artistId] is its first album artist, null when the cache does not know it. */
@Immutable
data class AlbumCard(
    val id: String,
    val name: String,
    val artist: String,
    val cover: CoverArt?,
    val artistId: String? = null
)

/**
 * One track of the quick picks. [artists] is the display artist text. [albumId] is null when the track has no album in
 * the cache. [isFavorite] is true when the track is starred.
 */
@Immutable
data class QuickPick(
    val id: String,
    val title: String,
    val artists: String,
    val cover: CoverArt?,
    val albumId: String?,
    val isFavorite: Boolean
)

/** One tile of the home grid. */
@Immutable
sealed interface HomeTile {
    /** The starred tracks. Shown only when at least one track is starred. */
    @Immutable
    data object Favorites : HomeTile

    @Immutable
    data class PlaylistTile(val id: String, val name: String, val cover: CoverArt?) : HomeTile

    @Immutable
    data class AlbumTile(val id: String, val name: String, val cover: CoverArt?, val artistId: String? = null) :
        HomeTile
}

/** One tile of the category grid shown instead of the quick access on an account with no favorite or playlist. */
@Immutable
sealed interface CategoryTile {
    /** The random albums. */
    @Immutable
    data object Random : CategoryTile

    /** One of the main genres. [name] is the genre as the server names it. */
    @Immutable
    data class GenreTile(val name: String) : CategoryTile
}

/** One artist of the artists row. */
@Immutable
data class ArtistCard(val id: String, val name: String, val cover: CoverArt?)

/** One genre carousel: the albums of the genre [name]. */
@Immutable
data class GenreRow(val name: String, val albums: List<AlbumCard>)

/**
 * What the home screen shows, read from the cache. [quickPicks] holds at most 25 tracks in display order (played
 * ones first). [latestFromTopArtists] holds the newest albums of the most played artists. [isEmptyCache] is true
 * when no row was ever fetched. A section without item is an empty list: [genreRows] never holds a genre without
 * album. [categoryTiles] is filled only when [tiles] is empty (no favorite, no playlist, no recent album) and
 * something was fetched. The decades row has no data here: its four decades are fixed and built by the screen.
 */
@Immutable
data class HomeContent(
    val tiles: List<HomeTile>,
    val categoryTiles: List<CategoryTile>,
    val quickPicks: List<QuickPick>,
    val recent: List<AlbumCard>,
    val latestFromTopArtists: List<AlbumCard>,
    val newest: List<AlbumCard>,
    val random: List<AlbumCard>,
    val artists: List<ArtistCard>,
    val genreRows: List<GenreRow>,
    val isEmptyCache: Boolean
)
