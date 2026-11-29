package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.CoverArt

/**
 * The item a "..." menu opens on. [favorite] and [pinned] are the state when the target was built; the menu reads
 * them again while it is open. [favoritePending] is true while a star change waits to be sent to the server.
 */
sealed interface MenuTarget {
    val id: String
    val cover: CoverArt?

    @Immutable
    data class Track(
        override val id: String,
        val title: String,
        val artists: List<ArtistLink>,
        val albumId: String?,
        override val cover: CoverArt?,
        val favorite: Boolean,
        val favoritePending: Boolean = false
    ) : MenuTarget

    @Immutable
    data class Album(
        override val id: String,
        val name: String,
        val artist: String,
        val artistId: String?,
        override val cover: CoverArt?,
        val favorite: Boolean,
        val pinned: Boolean,
        val favoritePending: Boolean = false
    ) : MenuTarget

    @Immutable
    data class Artist(
        override val id: String,
        val name: String,
        val albumCount: Int,
        override val cover: CoverArt?,
        val favorite: Boolean,
        val pinned: Boolean,
        val favoritePending: Boolean = false
    ) : MenuTarget

    @Immutable
    data class Playlist(
        override val id: String,
        val name: String,
        val owner: String?,
        val songCount: Int,
        override val cover: CoverArt?,
        val pinned: Boolean
    ) : MenuTarget
}
