package party.maigo.music.core.data.favorites

import party.maigo.music.core.database.dao.FavoriteAlbumRow
import party.maigo.music.core.database.dao.FavoriteArtistRow
import party.maigo.music.core.database.dao.FavoriteTrackRow
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteArtistRef
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.home.CoverArt

/** Favorites rows to list models. Every listed row is starred; [FavoriteState.pending] comes from the `outbox`. */
internal fun FavoritesSort.byName() = this == FavoritesSort.AToZ

internal fun FavoriteTrackRow.toModel(serverId: String) = FavoriteTrack(
    id = id,
    title = title,
    artist = displayArtist,
    albumId = albumId,
    durationMs = durationMs,
    cover = cover(serverId, coverArtId),
    state = FavoriteState(starred = true, pending = pending),
    artists = artists.map { FavoriteArtistRef(it.id, it.name) }
)

internal fun FavoriteAlbumRow.toModel(serverId: String) = FavoriteAlbum(
    id = id,
    name = name,
    artist = displayArtist,
    year = year,
    cover = cover(serverId, coverArtId),
    state = FavoriteState(starred = true, pending = pending),
    artistId = artistId
)

internal fun FavoriteArtistRow.toModel(serverId: String) = FavoriteArtist(
    id = id,
    name = name,
    albumCount = albumCount,
    cover = cover(serverId, coverArtId),
    state = FavoriteState(starred = true, pending = pending)
)

private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }
