package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** An artist of the synced catalog. [id] is the remote id, scoped by server. Times are epoch millis. */
@Immutable
data class Artist(
    val id: String,
    val name: String,
    val albumCount: Int = 0,
    val starredAt: Long? = null,
    val coverArtId: String? = null
)
