package party.maigo.music.core.data.library

import party.maigo.music.core.database.dao.LibraryAlbumRow
import party.maigo.music.core.database.dao.LibraryArtistRow
import party.maigo.music.core.database.dao.LibraryDao
import party.maigo.music.core.database.dao.LibraryPlaylistRow
import party.maigo.music.core.database.dao.LibraryTrackRow
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.AlbumItem
import party.maigo.music.core.model.library.ArtistItem
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.LibraryTrackItem
import party.maigo.music.core.model.library.PlaylistItem

/** Library rows to row models. Pure. */
internal fun LibraryAlbumRow.toItem(serverId: String) =
    AlbumItem(id, name, displayArtist, artistId, year, cover(serverId, coverArtId), favorite = starredAt != null)

internal fun LibraryArtistRow.toItem(serverId: String) =
    ArtistItem(id, name, albumCount, cover(serverId, coverArtId), favorite = starredAt != null)

internal fun LibraryPlaylistRow.toItem(serverId: String) =
    PlaylistItem(id, name, ownerName, songCount, cover(serverId, coverArtId))

/** A track row names its artists whenever it has some, as on a playlist page. */
internal fun LibraryTrackRow.toItem(serverId: String) = LibraryTrackItem(
    TrackItem(
        id = id,
        title = title,
        number = null,
        artists = LibraryDao.artistIdsOf(artistIds).map { ArtistLink(it, ArtistRole.ARTIST) },
        displayArtist = displayArtist,
        showArtists = displayArtist.isNotBlank(),
        durationMs = durationMs,
        favorite = starredAt != null,
        albumId = albumId,
        cover = cover(serverId, coverArtId)
    )
)

private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }
