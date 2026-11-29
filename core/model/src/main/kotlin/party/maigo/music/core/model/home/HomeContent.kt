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

/** One artist of a quick pick: its [id] and its [name], blank when the cache has no row for that artist. */
@Immutable
data class QuickPickArtist(val id: String, val name: String)

/**
 * One track of the quick picks. [artists] is the display artist text, [artistLinks] its artists in order
 * (empty when the cache knows none). [albumId] is null when the track has no album in the cache. [isFavorite] is true
 * when the track is starred.
 */
@Immutable
data class QuickPick(
    val id: String,
    val title: String,
    val artists: String,
    val cover: CoverArt?,
    val albumId: String?,
    val isFavorite: Boolean,
    val artistLinks: List<QuickPickArtist> = emptyList()
)

/** One artist of the artists row. */
@Immutable
data class ArtistCard(val id: String, val name: String, val cover: CoverArt?)

/** One genre carousel: the albums of the genre [name]. */
@Immutable
data class GenreRow(val name: String, val albums: List<AlbumCard>)

/**
 * What the home screen shows, read from the cache. [quickPicks] holds at most 25 tracks in display order (played
 * ones first). [latestFromTopArtists] holds the newest albums of the most played artists. [isEmptyCache] is true
 * when no row was ever fetched. [hasFavorites] is true when at least one track is starred, [hasPlays] when the account
 * was listened to (a recent album, or a quick pick played at least once): with either, the grid opens on the
 * favorites tile, followed by the first quick picks; a new account has neither. A section without item is an empty
 * list: [genreRows] never holds a genre without album. The decades row has no data here: its four decades are
 * fixed and built by the screen.
 */
@Immutable
data class HomeContent(
    val hasFavorites: Boolean,
    val quickPicks: List<QuickPick>,
    val recent: List<AlbumCard>,
    val latestFromTopArtists: List<AlbumCard>,
    val newest: List<AlbumCard>,
    val random: List<AlbumCard>,
    val artists: List<ArtistCard>,
    val genreRows: List<GenreRow>,
    val isEmptyCache: Boolean,
    val hasPlays: Boolean = false
)
