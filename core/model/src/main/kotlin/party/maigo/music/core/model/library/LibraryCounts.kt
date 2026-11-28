package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** Row counts of the synced catalog for one server. [favorites] counts starred tracks, albums and artists. */
@Immutable
data class LibraryCounts(
    val artists: Int = 0,
    val albums: Int = 0,
    val tracks: Int = 0,
    val playlists: Int = 0,
    val favorites: Int = 0
)
