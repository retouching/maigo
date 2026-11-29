package party.maigo.music.feature.library.album

import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.detail.durationOf
import party.maigo.music.feature.library.detail.favoriteStateOf
import party.maigo.music.feature.library.detail.toMenu
import party.maigo.music.feature.library.detail.trackDurationText

/**
 * The album page from the cached album. Pure, run off the main thread: gradients, durations and row keys are
 * computed here, never during composition. A single disc gives no header; numbers come from the server (they start
 * again on each disc) or follow the order on the disc when missing.
 */
internal fun AlbumDetail.toUi(): AlbumUi {
    val artistName = displayArtist.takeIf { it.isNotBlank() }
    val albumArtist = artist?.artistId?.let { MaigoMenuArtist(it, artistName.orEmpty()) }
    val several = discs.size > 1
    val rows = buildList {
        discs.forEach { disc ->
            if (several) add(AlbumRowUi.Disc(disc.number))
            disc.tracks.forEachIndexed { index, track -> add(track.toRow(index, albumArtist)) }
        }
    }
    return AlbumUi(
        id = id,
        title = name,
        artistName = artistName,
        artistId = artist?.artistId,
        cover = cover,
        placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
        meta = DetailMeta(year, songCount, durationOf(durationMs)),
        favorite = favoriteStateOf(favorite, favoritePending),
        rows = rows.toImmutableList(),
        menu = DetailMenuUi(
            target = MenuTarget.Album(
                id = id,
                name = name,
                artist = displayArtist,
                artistId = artist?.artistId,
                cover = cover,
                favorite = favorite,
                pinned = false,
                favoritePending = favoritePending
            ),
            subtitle = displayArtist
        )
    )
}

private fun TrackItem.toRow(index: Int, albumArtist: MaigoMenuArtist?) = AlbumRowUi.Track(
    key = "track-$id",
    id = id,
    number = number ?: (index + 1),
    title = title,
    artists = displayArtist.takeIf { showArtists && it.isNotBlank() },
    durationText = trackDurationText(durationMs),
    favorite = favoriteStateOf(favorite, favoritePending),
    menu = toMenu(albumArtist)
)
