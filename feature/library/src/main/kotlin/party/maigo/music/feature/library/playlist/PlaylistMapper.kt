package party.maigo.music.feature.library.playlist

import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.detail.PlaylistDetail
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.detail.durationOf
import party.maigo.music.feature.library.detail.favoriteStateOf
import party.maigo.music.feature.library.detail.toMenu
import party.maigo.music.feature.library.detail.trackDurationText

private const val MOSAIC_COVERS = 4

/**
 * The playlist page from the cached playlist. Pure, run off the main thread: gradients, durations and row keys are
 * computed here, never during composition. The art is the cover of the server when it has one, else the mosaic of
 * the first four covers, else the gradient of the playlist id.
 */
internal fun PlaylistDetail.toUi(): PlaylistUi = PlaylistUi(
    id = id,
    title = name,
    owner = owner?.takeIf { it.isNotBlank() },
    art = artOf(),
    meta = DetailMeta(null, songCount, durationOf(durationMs)),
    rows = tracks.toRows().toImmutableList(),
    menu = DetailMenuUi(
        target = MenuTarget.Playlist(
            id = id,
            name = name,
            owner = owner,
            songCount = songCount,
            cover = cover,
            pinned = false
        ),
        subtitle = ""
    )
)

private fun coverItem(cover: CoverArt) = MaigoDetailCoverItem(cover, coverPlaceholderFor(cover.coverArtId))

private fun PlaylistDetail.artOf(): MaigoDetailArt {
    val own = cover
    return if (own != null) {
        MaigoDetailArt.PlaylistCover(coverItem(own))
    } else {
        MaigoDetailArt.Playlist(mosaic.take(MOSAIC_COVERS).map(::coverItem).toImmutableList(), coverPlaceholderFor(id))
    }
}

private fun List<TrackItem>.toRows(): List<PlaylistRowUi> {
    val seen = mutableMapOf<String, Int>()
    return map { track ->
        val occurrence = seen.merge(track.id, 1, Int::plus) ?: 1
        track.toRow(occurrence)
    }
}

private fun TrackItem.toRow(occurrence: Int) = PlaylistRowUi(
    key = "track-$id-$occurrence",
    id = id,
    title = title,
    artists = displayArtist.takeIf { showArtists && it.isNotBlank() },
    durationText = trackDurationText(durationMs),
    favorite = favoriteStateOf(favorite, favoritePending),
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = toMenu(albumArtist = null)
)
