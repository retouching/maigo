package party.maigo.music.core.data.search

import party.maigo.music.core.data.catalog.MappedAlbum
import party.maigo.music.core.data.catalog.MappedTrack
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.search.SearchAlbum
import party.maigo.music.core.model.search.SearchArtist
import party.maigo.music.core.model.search.SearchArtistRef
import party.maigo.music.core.model.search.SearchTrack

internal fun TrackEntity.toResult(serverId: String, artistIds: List<String>, names: Map<String, String>) = SearchTrack(
    id = id,
    title = title,
    artist = displayArtist,
    albumId = albumId,
    durationMs = durationMs,
    year = year,
    cover = cover(serverId, coverArtId),
    artists = artistIds.map { SearchArtistRef(it, names[it].orEmpty()) }
)

internal fun ArtistEntity.toResult(serverId: String) =
    SearchArtist(id = id, name = name, albumCount = albumCount, cover = cover(serverId, coverArtId))

internal fun AlbumEntity.toResult(serverId: String, artistId: String?) = SearchAlbum(
    id = id,
    name = name,
    artist = displayArtist,
    year = year,
    cover = cover(serverId, coverArtId),
    artistId = artistId
)

internal fun MappedAlbum.toWrite() = AlbumWrite(album, artists, genres, albumGenres)

internal fun MappedTrack.toWrite() = TrackWrite(track, artists, genres, trackGenres)

private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }
