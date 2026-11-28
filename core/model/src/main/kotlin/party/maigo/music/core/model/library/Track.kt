package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** A track of the synced catalog. [id] is the remote id, scoped by server. Times are epoch millis. */
@Immutable
data class Track(
    val id: String,
    val albumId: String?,
    val title: String,
    val displayArtist: String,
    val durationMs: Long,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val playCount: Int = 0,
    val playedAt: Long? = null,
    val createdAt: Long? = null,
    val starredAt: Long? = null,
    val coverArtId: String? = null,
    val artists: List<ArtistLink> = emptyList()
)
