package party.maigo.music.core.model.favorites

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.CoverArt

/** The items that carry a favorite star on the server. */
enum class FavoriteKind { Track, Album, Artist }

/**
 * The star an item shows: [starred] is the last state asked for, sent or not, and [pending] is true while that
 * change still waits to be sent to the server.
 */
@Immutable
data class FavoriteState(val starred: Boolean, val pending: Boolean) {
    companion object {
        val NotStarred = FavoriteState(starred = false, pending = false)
    }
}

/** An artist a favorite points to; [name] is empty when the cache does not know the artist row. */
@Immutable
data class FavoriteArtistRef(val id: String, val name: String)

/**
 * One favorite track of the list. [artist] is the display artist, empty when the server has none. [artists] are the
 * artists the « Go to artist » entries open: the track's own links, else the links of its album.
 */
@Immutable
data class FavoriteTrack(
    val id: String,
    val title: String,
    val artist: String,
    val albumId: String?,
    val durationMs: Long,
    val cover: CoverArt?,
    val state: FavoriteState,
    val artists: List<FavoriteArtistRef> = emptyList()
)

/** One favorite album of the grid. [artistId] is its first album artist, null when none is cached. */
@Immutable
data class FavoriteAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val year: Int?,
    val cover: CoverArt?,
    val state: FavoriteState,
    val artistId: String? = null
)

/** One favorite artist of the list. */
@Immutable
data class FavoriteArtist(
    val id: String,
    val name: String,
    val albumCount: Int,
    val cover: CoverArt?,
    val state: FavoriteState
)

/** The orders of the favorites lists. */
enum class FavoritesSort {
    /** Latest star first. */
    RecentlyAdded,

    /** By normalized name or title. */
    AToZ;

    companion object {
        val Default = RecentlyAdded
    }
}

/** How many favorites of one kind there are and their total length (0 for artists). */
@Immutable
data class FavoritesSummary(val count: Int, val durationMs: Long) {
    companion object {
        val Empty = FavoritesSummary(count = 0, durationMs = 0L)
    }
}
