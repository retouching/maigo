package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** A playlist of the synced catalog. [id] is the remote id, scoped by server. Times are epoch millis. */
@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val ownerName: String? = null,
    val isPublic: Boolean = false,
    val songCount: Int = 0,
    val durationMs: Long = 0L,
    val changedAt: Long? = null,
    val coverArtId: String? = null
)
