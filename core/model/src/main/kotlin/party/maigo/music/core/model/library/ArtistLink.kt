package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable

/** Link from an album or a track to one of its artists, by remote artist id. */
@Immutable
data class ArtistLink(val artistId: String, val role: ArtistRole)
