package party.maigo.music.feature.home

import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CategoryTile
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget

private const val RECENT = "recent"
private const val FREQUENT = "frequent"
private const val NEWEST = "newest"
private const val RANDOM = "random"

/** The four decades of the home, newest first. 1990 is the exact ten years, the other three the filter sheet's. */
private val DECADES = listOf(
    2020 to Decade.From2020,
    2010 to Decade.Y2010s,
    2000 to Decade.Y2000s,
    1990 to Decade.Exact(1990)
)

/**
 * The cached home as ui models. The cover placeholders and the genre and decade gradients are computed here, off
 * the main thread. The category tiles take the place of the quick-access tiles: the cache fills them only when
 * there is no favorite, no playlist and no recent album.
 */
internal fun HomeContent.toLoaded() = HomeUiContent.Loaded(
    tileRows = (tiles.map { it.toUi() } + categoryTiles.map { it.toUi() }).inRows(),
    recent = recent.map { it.toUi(RECENT) }.toImmutableList(),
    frequent = latestFromTopArtists.map { it.toUi(FREQUENT) }.toImmutableList(),
    newest = newest.map { it.toUi(NEWEST) }.toImmutableList(),
    random = random.map { it.toUi(RANDOM) }.toImmutableList(),
    artists = artists.map { it.toUi() }.toImmutableList(),
    decades = DECADES.map { (year, decade) ->
        HomeDecadeUi("decade-$year", year, decade, coverPlaceholderFor("decade-$year"))
    }.toImmutableList(),
    genreRows = genreRows.map { it.toUi() }.toImmutableList()
)

/** True when the server holds nothing to show. The fixed decades do not count. */
internal fun HomeContent.isLibraryEmpty(): Boolean = tiles.isEmpty() &&
    categoryTiles.isEmpty() &&
    recent.isEmpty() &&
    quickPicks.isEmpty() &&
    latestFromTopArtists.isEmpty() &&
    newest.isEmpty() &&
    random.isEmpty() &&
    artists.isEmpty() &&
    genreRows.isEmpty()

private fun HomeTile.toUi(): HomeTileUi = when (this) {
    HomeTile.Favorites -> HomeTileUi.Favorites
    is HomeTile.PlaylistTile -> HomeTileUi.Media(
        key = "tile-playlist-$id",
        title = name,
        cover = cover,
        placeholder = placeholder(cover, id),
        menu = MenuTarget.Playlist(id, name, owner = null, songCount = 0, cover = cover, pinned = false)
    )
    is HomeTile.AlbumTile -> HomeTileUi.Media(
        key = "tile-album-$id",
        title = name,
        cover = cover,
        placeholder = placeholder(cover, id),
        menu = MenuTarget.Album(
            id,
            name,
            artist = "",
            artistId = artistId,
            cover = cover,
            favorite = false,
            pinned = false
        )
    )
}

private fun CategoryTile.toUi(): HomeTileUi = when (this) {
    CategoryTile.Random -> HomeTileUi.Random
    is CategoryTile.GenreTile -> HomeTileUi.Genre("category-genre-$name", name, coverPlaceholderFor("genre-$name"))
}

private fun AlbumCard.toUi(row: String) = HomeAlbumUi(
    key = "$row-$id",
    title = name,
    subtitle = artist,
    cover = cover,
    placeholder = placeholder(cover, id),
    menu = MenuTarget.Album(id, name, artist, artistId, cover = cover, favorite = false, pinned = false)
)

private fun ArtistCard.toUi() = HomeArtistUi(
    key = "artist-$id",
    name = name,
    cover = cover,
    placeholder = placeholder(cover, id),
    menu = MenuTarget.Artist(id, name, albumCount = 0, cover = cover, favorite = false, pinned = false)
)

private fun GenreRow.toUi() = HomeGenreRowUi(
    name = name,
    albums = albums.map { it.toUi("genre-$name") }.toImmutableList()
)

private fun placeholder(cover: CoverArt?, id: String) = coverPlaceholderFor(cover?.coverArtId ?: id)
