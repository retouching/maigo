package party.maigo.music.feature.library.tab

import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.library.AlbumItem
import party.maigo.music.core.model.library.ArtistItem
import party.maigo.music.core.model.library.LibraryItem
import party.maigo.music.core.model.library.LibraryTrackItem
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.core.model.library.PlaylistItem
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.favoriteStateOf
import party.maigo.music.feature.library.detail.toMenu
import party.maigo.music.feature.library.detail.trackDurationText

/**
 * One row of a library list. Pure, run off the composition: gradients, the « artist, year » line and the durations
 * are computed here. The menu targets start unpinned; the open menu reads the real state.
 */
internal fun LibraryItem.toRow(): LibraryRowUi = when (this) {
    is AlbumItem -> toRow()
    is ArtistItem -> toRow()
    is PlaylistItem -> toRow()
    is LibraryTrackItem -> toRow()
}

private fun AlbumItem.toRow() = LibraryRowUi.Album(
    key = key,
    id = id,
    title = name,
    artist = artist,
    listSubtitle = listOfNotNull(artist.takeIf { it.isNotBlank() }, year?.takeIf { it > 0 }?.toString())
        .joinToString(", "),
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = LibraryMenuUi(
        DetailMenuUi(MenuTarget.Album(id, name, artist, artistId, cover, favorite, pinned = false), artist),
        LibraryMenuSubtitle.Text(artist)
    )
)

private fun ArtistItem.toRow() = LibraryRowUi.Artist(
    key = key,
    id = id,
    name = name,
    albumCount = albumCount,
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = LibraryMenuUi(
        DetailMenuUi(MenuTarget.Artist(id, name, albumCount, cover, favorite, pinned = false), ""),
        LibraryMenuSubtitle.Albums(albumCount)
    )
)

private fun PlaylistItem.toRow(): LibraryRowUi.Playlist {
    val shownOwner = owner?.takeIf { it.isNotBlank() }
    return LibraryRowUi.Playlist(
        key = key,
        id = id,
        name = name,
        songCount = songCount,
        owner = shownOwner,
        cover = cover,
        placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
        menu = LibraryMenuUi(
            DetailMenuUi(MenuTarget.Playlist(id, name, owner, songCount, cover, pinned = false), ""),
            LibraryMenuSubtitle.Tracks(songCount, shownOwner)
        )
    )
}

private fun LibraryTrackItem.toRow(): LibraryRowUi.Track {
    val menu = track.toMenu(albumArtist = null)
    return LibraryRowUi.Track(
        key = key,
        id = id,
        title = track.title,
        artists = track.displayArtist.takeIf { it.isNotBlank() },
        durationText = trackDurationText(track.durationMs),
        favorite = favoriteStateOf(track.favorite, track.favoritePending),
        cover = track.cover,
        placeholder = coverPlaceholderFor(track.cover?.coverArtId ?: id),
        menu = LibraryMenuUi(menu, LibraryMenuSubtitle.Text(menu.subtitle))
    )
}

/**
 * A pinned tile from the copy kept with the pin. Its menu is built from that copy: the album artist id and the
 * counts are not kept, so the album menu has no « Go to artist » and the others say « Artist » / « Playlist ».
 */
internal fun Pin.toTile(): PinTileUi {
    val menu = when (kind) {
        PinKind.Album -> LibraryMenuUi(
            DetailMenuUi(
                MenuTarget.Album(id, name, subtitle.orEmpty(), null, cover, favorite = false, pinned = true),
                subtitle.orEmpty()
            ),
            LibraryMenuSubtitle.Text(subtitle.orEmpty())
        )
        PinKind.Artist -> LibraryMenuUi(
            DetailMenuUi(MenuTarget.Artist(id, name, 0, cover, favorite = false, pinned = true), ""),
            LibraryMenuSubtitle.ArtistLabel
        )
        PinKind.Playlist -> LibraryMenuUi(
            DetailMenuUi(MenuTarget.Playlist(id, name, subtitle, 0, cover, pinned = true), ""),
            LibraryMenuSubtitle.PlaylistLabel
        )
    }
    return PinTileUi(
        key = "pin-${kind.name.lowercase()}-$id",
        kind = kind,
        id = id,
        title = name,
        cover = cover,
        placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
        menu = menu
    )
}
