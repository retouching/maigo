package party.maigo.music.core.data.detail

import party.maigo.music.core.database.dao.AlbumSnapshot
import party.maigo.music.core.database.dao.ArtistSnapshot
import party.maigo.music.core.database.dao.PlaylistSnapshot
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistAlbum
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.core.model.detail.PlaylistDetail
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole

/** Page snapshots to page models. Pure. */
internal fun AlbumSnapshot.toDetail(serverId: String): AlbumDetail {
    val albumCover = cover(serverId, album.coverArtId)
    val albumArtistIds = albumArtists.map { it.artistId }.toSet()
    val links = trackArtists.groupBy { it.ownerId }
    val items = tracks.map { track ->
        val artists = links[track.id].orEmpty()
        val differs = if (artists.isNotEmpty() && albumArtistIds.isNotEmpty()) {
            artists.map { it.artistId }.toSet() != albumArtistIds
        } else {
            track.displayArtist.isNotBlank() && track.displayArtist != album.displayArtist
        }
        track.toItem(
            serverId = serverId,
            artists = artists,
            showArtists = differs,
            number = track.trackNumber,
            fallback = albumCover,
            names = artistNames,
            pending = pending
        )
    }
    val discs = tracks.zip(items)
        .groupBy({ it.first.discNumber ?: 1 }, { it.second })
        .toSortedMap()
        .map { (number, discTracks) -> Disc(number, discTracks) }
    return AlbumDetail(
        id = album.id,
        name = album.name,
        artist = albumArtists.firstOrNull()?.let { ArtistLink(it.artistId, ArtistRole.ALBUM_ARTIST) },
        displayArtist = album.displayArtist,
        year = album.year,
        songCount = album.songCount,
        durationMs = album.durationMs,
        cover = albumCover,
        favorite = album.starredAt != null,
        discs = discs,
        favoritePending = OutboxKey(StarKind.ALBUM, album.id) in pending
    )
}

internal fun ArtistSnapshot.toDetail(serverId: String) = ArtistDetail(
    id = artist.id,
    name = artist.name,
    albumCount = artist.albumCount,
    cover = cover(serverId, artist.coverArtId),
    favorite = artist.starredAt != null,
    albums = albums.map { ArtistAlbum(it.toCard(serverId), it.year) },
    favoritePending = OutboxKey(StarKind.ARTIST, artist.id) in pending
)

internal fun PlaylistSnapshot.toDetail(serverId: String): PlaylistDetail {
    val links = trackArtists.groupBy { it.ownerId }
    val items = tracks.map { track ->
        track.toItem(
            serverId = serverId,
            artists = links[track.id].orEmpty(),
            showArtists = track.displayArtist.isNotBlank(),
            number = null,
            fallback = null,
            names = artistNames,
            pending = pending
        )
    }
    return PlaylistDetail(
        id = playlist.id,
        name = playlist.name,
        owner = playlist.ownerName,
        songCount = playlist.songCount,
        durationMs = playlist.durationMs,
        cover = cover(serverId, playlist.coverArtId),
        mosaic = items.mapNotNull { it.cover }.distinct().take(MOSAIC_SIZE),
        tracks = items
    )
}

@Suppress("LongParameterList") // one row and what the page around it tells
private fun TrackEntity.toItem(
    serverId: String,
    artists: List<TrackArtistEntity>,
    showArtists: Boolean,
    number: Int?,
    fallback: CoverArt?,
    names: Map<String, String>,
    pending: Set<OutboxKey>
) = TrackItem(
    id = id,
    title = title,
    number = number,
    artists = artists.map { ArtistLink(it.artistId, ArtistRole.ARTIST) },
    displayArtist = displayArtist,
    showArtists = showArtists,
    durationMs = durationMs,
    favorite = starredAt != null,
    albumId = albumId,
    cover = cover(serverId, coverArtId) ?: fallback,
    favoritePending = OutboxKey(StarKind.TRACK, id) in pending,
    artistNames = artists.mapNotNull { link -> names[link.artistId]?.let { link.artistId to it } }.toMap()
)

private fun AlbumEntity.toCard(serverId: String) =
    AlbumCard(id = id, name = name, artist = displayArtist, cover = cover(serverId, coverArtId))

private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }

private const val MOSAIC_SIZE = 4
