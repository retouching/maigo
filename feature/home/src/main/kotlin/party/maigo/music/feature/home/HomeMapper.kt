package party.maigo.music.feature.home

import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile

private const val RECENT = "recent"
private const val FREQUENT = "frequent"
private const val NEWEST = "newest"

/** The cached home as ui models. The cover placeholders are computed here, off the main thread. */
internal fun HomeContent.toLoaded() = HomeUiContent.Loaded(
    tileRows = tiles.map { it.toUi() }.chunked(TILES_PER_ROW).map { it.toImmutableList() }.toImmutableList(),
    recent = recent.map { it.toUi(RECENT) }.toImmutableList(),
    frequent = frequent.map { it.toUi(FREQUENT) }.toImmutableList(),
    newest = newest.map { it.toUi(NEWEST) }.toImmutableList()
)

internal fun HomeUiContent.Loaded.isEmpty(): Boolean =
    tileRows.isEmpty() && recent.isEmpty() && frequent.isEmpty() && newest.isEmpty()

private fun HomeTile.toUi(): HomeTileUi = when (this) {
    HomeTile.Favorites -> HomeTileUi.Favorites
    is HomeTile.PlaylistTile -> HomeTileUi.Media("tile-playlist-$id", name, cover, placeholder(cover, id))
    is HomeTile.AlbumTile -> HomeTileUi.Media("tile-album-$id", name, cover, placeholder(cover, id))
}

private fun AlbumCard.toUi(row: String) = HomeAlbumUi(
    key = "$row-$id",
    title = name,
    subtitle = artist,
    cover = cover,
    placeholder = placeholder(cover, id)
)

private fun placeholder(cover: CoverArt?, id: String) = coverPlaceholderFor(cover?.coverArtId ?: id)
