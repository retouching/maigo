package party.maigo.music.core.model.home

import androidx.compose.runtime.Immutable

/** The cover art of an item, scoped by server. Its URL is built at display time, never stored. */
@Immutable
data class CoverArt(val serverId: String, val coverArtId: String)

/** One album of a home row. */
@Immutable
data class AlbumCard(val id: String, val name: String, val artist: String, val cover: CoverArt?)

/** One tile of the home grid. */
@Immutable
sealed interface HomeTile {
    /** The starred tracks. Shown only when at least one track is starred. */
    @Immutable
    data object Favorites : HomeTile

    @Immutable
    data class PlaylistTile(val id: String, val name: String, val cover: CoverArt?) : HomeTile

    @Immutable
    data class AlbumTile(val id: String, val name: String, val cover: CoverArt?) : HomeTile
}

/**
 * What the home screen shows, read from the cache. [fetchedAt] is the oldest refresh of the three rows in epoch
 * millis, null when none was ever fetched. [isEmptyCache] is true when no row was ever fetched.
 */
@Immutable
data class HomeContent(
    val tiles: List<HomeTile>,
    val recent: List<AlbumCard>,
    val frequent: List<AlbumCard>,
    val newest: List<AlbumCard>,
    val fetchedAt: Long?,
    val isEmptyCache: Boolean
)
