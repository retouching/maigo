package party.maigo.music.feature.library.detail

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.library.MenuTarget

/** The « … » menu of a track row, on an album or a playlist. [albumArtist] is the album's own, null on a playlist. */
internal fun TrackItem.toMenu(albumArtist: MaigoMenuArtist?) = DetailMenuUi(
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
