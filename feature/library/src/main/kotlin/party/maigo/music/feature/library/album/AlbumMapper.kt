package party.maigo.music.feature.library.album

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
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
    menu = DetailMenuUi(
        target = MenuTarget.Track(
            id = id,
            title = title,
            artists = artists,
            albumId = albumId,
            cover = cover,
            favorite = favorite,
            favoritePending = favoritePending
        ),
        subtitle = displayArtist,
        artists = menuArtists(albumArtist)
    )
)

/**
 * The artists a track menu opens. One artist is named by the cache or by the track's display text (the entry reads
 * « Aller à l'artiste » anyway). With several, the menu names those the cache knows; when it knows none, the first
 * still opens under the generic entry. A track without its own links opens the album artist.
 */
private fun TrackItem.menuArtists(albumArtist: MaigoMenuArtist?): ImmutableList<MaigoMenuArtist> {
    val first = artists.firstOrNull()?.artistId
    return when {
        first == null -> albumArtist?.let { persistentListOf(it) } ?: persistentListOf()
        artists.size == 1 -> persistentListOf(MaigoMenuArtist(first, artistNames[first] ?: displayArtist))
        else -> artists.mapNotNull { link -> artistNames[link.artistId]?.let { MaigoMenuArtist(link.artistId, it) } }
            .ifEmpty { listOf(MaigoMenuArtist(first, displayArtist)) }
            .toImmutableList()
    }
}
