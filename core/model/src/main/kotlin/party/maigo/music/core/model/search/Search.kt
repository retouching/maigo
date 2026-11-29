package party.maigo.music.core.model.search

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.CoverArt

/** Which kinds of result the search screen shows. */
enum class SearchFilter { All, Tracks, Artists, Albums }

/** The order of the results: search rank, normalized name, or year (newest first). The caller applies it. */
enum class SearchSort { Relevance, AToZ, Year }

/** One track result, [year] null when unknown. [artist] is the display artist, empty when the server has none. */
@Immutable
data class SearchTrack(
    val id: String,
    val title: String,
    val artist: String,
    val albumId: String?,
    val durationMs: Long,
    val year: Int?,
    val cover: CoverArt?
)

/** One artist result. */
@Immutable
data class SearchArtist(val id: String, val name: String, val albumCount: Int, val cover: CoverArt?)

/** One album result. */
@Immutable
data class SearchAlbum(val id: String, val name: String, val artist: String, val year: Int?, val cover: CoverArt?)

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
