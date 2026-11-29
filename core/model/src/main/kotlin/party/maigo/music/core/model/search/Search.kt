package party.maigo.music.core.model.search

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.CoverArt

/** Which kinds of result the search screen shows. */
enum class SearchFilter { All, Tracks, Artists, Albums }

/** The order of the results: search rank, normalized name, or year (newest first). The caller applies it. */
enum class SearchSort { Relevance, AToZ, Year }

/** An artist a result links to. [name] is empty when the artist row is not in the cache. */
@Immutable
data class SearchArtistRef(val id: String, val name: String)

/**
 * One track result, [year] null when unknown. [artist] is the display artist, empty when the server has none.
 * [artists] are the linked artists in order (empty when the answer had no link).
 */
@Immutable
data class SearchTrack(
    val id: String,
    val title: String,
    val artist: String,
    val albumId: String?,
    val durationMs: Long,
    val year: Int?,
    val cover: CoverArt?,
    val artists: List<SearchArtistRef> = emptyList()
)

/** One artist result. */
@Immutable
data class SearchArtist(val id: String, val name: String, val albumCount: Int, val cover: CoverArt?)

/** One album result. [artistId] is its first linked artist, null when none is known. */
@Immutable
data class SearchAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val year: Int?,
    val cover: CoverArt?,
    val artistId: String? = null
)

/**
 * The results of one query, whole: the screen takes a few of each kind under the "All" filter. [isServerPending] is
 * true while the server is being asked (the thin bar under the field); it stays false offline.
 */
@Immutable
data class SearchResults(
    val tracks: List<SearchTrack>,
    val artists: List<SearchArtist>,
    val albums: List<SearchAlbum>,
    val isServerPending: Boolean
) {
    companion object {
        val Empty = SearchResults(emptyList(), emptyList(), emptyList(), isServerPending = false)
    }
}

/** A recent search, as last typed. */
@Immutable
data class RecentSearch(val query: String)
