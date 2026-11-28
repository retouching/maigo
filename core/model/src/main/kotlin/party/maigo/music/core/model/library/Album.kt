package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** An album of the synced catalog. [id] is the remote id, scoped by server. Times are epoch millis. */
@Immutable
data class Album(
    val id: String,
    val name: String,
    val displayArtist: String,
    val year: Int? = null,
    val genre: String? = null,
    val songCount: Int = 0,
    val durationMs: Long = 0L,
    val playCount: Int = 0,
    val playedAt: Long? = null,
    val createdAt: Long? = null,
    val starredAt: Long? = null,
    val coverArtId: String? = null,
    val isCompilation: Boolean = false,
    val artists: List<ArtistLink> = emptyList()
)
