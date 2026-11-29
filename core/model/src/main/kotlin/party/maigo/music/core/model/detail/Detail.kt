package party.maigo.music.core.model.detail

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink

/**
 * One track row of an album or a playlist. [artists] are the track's own artist links and [displayArtist] their
 * display text. [showArtists] is true only when the row must name its artists: on an album, when they differ from
 * the album artist; on a playlist, whenever the track has an artist. [number] is the track number on its album,
 * null on a playlist. [favorite] is the star the row shows, a pending change included, and [favoritePending] is true
 * while that change waits to be sent. [artistNames] names the linked artists the cache knows (by artist id); an
 * artist never cached has no entry.
 */
@Immutable
data class TrackItem(
    val id: String,
    val title: String,
    val number: Int?,
    val artists: List<ArtistLink>,
    val displayArtist: String,
    val showArtists: Boolean,
    val durationMs: Long,
    val favorite: Boolean,
    val albumId: String?,
    val cover: CoverArt?,
    val favoritePending: Boolean = false,
    val artistNames: Map<String, String> = emptyMap()
)

/** The tracks of one disc, in order. An album with a single disc has one [Disc] and no "Disc N" header. */
@Immutable
data class Disc(val number: Int, val tracks: List<TrackItem>)

/**
 * What the album page shows, read from the cache. [artist] is the first album artist, null when there is none.
 * [favoritePending] is true while a change of [favorite] waits to be sent.
 */
@Immutable
data class AlbumDetail(
    val id: String,
    val name: String,
    val artist: ArtistLink?,
    val displayArtist: String,
    val year: Int?,
    val songCount: Int,
    val durationMs: Long,
    val cover: CoverArt?,
    val favorite: Boolean,
    val discs: List<Disc>,
    val favoritePending: Boolean = false
)

/** One album of an artist page. */
@Immutable
data class ArtistAlbum(val card: AlbumCard, val year: Int?)

/**
 * What the artist page shows. [cover] is null when the artist has no image (gradient and silhouette).
 * [favoritePending] is true while a change of [favorite] waits to be sent.
 */
@Immutable
data class ArtistDetail(
    val id: String,
    val name: String,
    val albumCount: Int,
    val cover: CoverArt?,
    val favorite: Boolean,
    val albums: List<ArtistAlbum>,
    val favoritePending: Boolean = false
)

/** What the playlist page shows. [mosaic] holds up to four distinct covers of its tracks, in order. */
@Immutable
data class PlaylistDetail(
    val id: String,
    val name: String,
    val owner: String?,
    val songCount: Int,
    val durationMs: Long,
    val cover: CoverArt?,
    val mosaic: List<CoverArt>,
    val tracks: List<TrackItem>
)
