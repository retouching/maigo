package party.maigo.music.feature.library.artist

import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.detail.ArtistAlbum
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.detail.DetailMenuUi
import party.maigo.music.feature.library.detail.favoriteStateOf

private const val GRID_COLUMNS = 2

/**
 * The artist page from the cached artist. Pure, run off the main thread: gradients, years and row keys are computed
 * here, never during composition. The picture is the artist's own `coverArt` and nothing else; without one the
 * gradient of the artist id shows with the silhouette. Albums run from the newest year to the oldest (those without
 * a year last, the server's order on a tie), paired for the 2 column grid.
 */
internal fun ArtistDetail.toUi(): ArtistUi {
    val rows = albums
        .distinctBy { it.card.id }
        .sortedByDescending { it.year ?: Int.MIN_VALUE }
        .map { it.toUi() }
        .chunked(GRID_COLUMNS)
        .map { ArtistAlbumRowUi("albums-${it.first().id}", it.first(), it.getOrNull(1)) }
    return ArtistUi(
        id = id,
        name = name,
        // The server's count: it can exceed the cached grid while the page is partial.
        albumCount = albumCount,
        art = MaigoDetailArt.Artist(MaigoDetailCoverItem(cover, coverPlaceholderFor(cover?.coverArtId ?: id))),
        favorite = favoriteStateOf(favorite, favoritePending),
        rows = rows.toImmutableList(),
        menu = DetailMenuUi(
            target = MenuTarget.Artist(
                id = id,
                name = name,
                albumCount = albumCount,
                cover = cover,
                favorite = favorite,
                pinned = false,
                favoritePending = favoritePending
            ),
            subtitle = ""
        )
    )
}

private fun ArtistAlbum.toUi() = ArtistAlbumUi(
    id = card.id,
    title = card.name,
    yearText = year?.toString().orEmpty(),
    cover = card.cover,
    placeholder = coverPlaceholderFor(card.cover?.coverArtId ?: card.id)
)
