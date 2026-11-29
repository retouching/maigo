package party.maigo.music.feature.home

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.QuickPick
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget

private const val RECENT = "recent"
private const val LATEST = "latest"
private const val NEWEST = "newest"
private const val RANDOM = "random"

/** The four decades of the home, newest first. 1990 is the exact ten years, the other three the filter sheet's. */
private val DECADES = listOf(
    2020 to Decade.From2020,
    2010 to Decade.Y2010s,
    2000 to Decade.Y2000s,
    1990 to Decade.Exact(1990)
)

private const val GRID_SIZE = 8

/**
 * The cached home as ui models. The cover placeholders and the genre and decade gradients are computed here, off
 * the main thread. The grid is the favorites tile (when a track is starred) then the quick picks, eight tiles in all.
 */
internal fun HomeContent.toLoaded() = HomeUiContent.Loaded(
    tileRows = tiles().inRows(),
    recent = recent.map { it.toUi(RECENT) }.toImmutableList(),
    latest = latestFromTopArtists.map { it.toUi(LATEST) }.toImmutableList(),
    newest = newest.map { it.toUi(NEWEST) }.toImmutableList(),
    random = random.map { it.toUi(RANDOM) }.toImmutableList(),
    artists = artists.map { it.toUi() }.toImmutableList(),
    decades = DECADES.map { (year, decade) ->
        HomeDecadeUi("decade-$year", year, decade, coverPlaceholderFor("decade-$year"))
    }.toImmutableList(),
    genreRows = genreRows.map { it.toUi() }.toImmutableList()
)

/**
 * The grid tiles: the favorites tile first, then quick picks up to [GRID_SIZE]. Only a new account, with no favorite
 * and nothing played, has no favorites tile.
 */
private fun HomeContent.tiles(): List<HomeTileUi> {
    val favorites = if (hasFavorites || hasPlays) listOf(HomeTileUi.Favorites) else emptyList()
    return favorites + quickPicks.take(GRID_SIZE - favorites.size).map { it.toTile() }
}

/** True when the server holds nothing to show. The fixed decades do not count. */
internal fun HomeContent.isLibraryEmpty(): Boolean = !hasFavorites &&
    recent.isEmpty() &&
    quickPicks.isEmpty() &&
    latestFromTopArtists.isEmpty() &&
    newest.isEmpty() &&
    random.isEmpty() &&
    artists.isEmpty() &&
    genreRows.isEmpty()

private fun QuickPick.toTile() = HomeTileUi.Track(
    key = "tile-track-$id",
    title = title,
    subtitle = artists.ifEmpty { null },
    cover = cover,
    placeholder = placeholder(cover, id),
    menu = MenuTarget.Track(
        id = id,
        title = title,
        artists = artistLinks.map { ArtistLink(it.id, ArtistRole.ARTIST) },
        albumId = albumId,
        cover = cover,
        favorite = isFavorite
    ),
    menuArtists = menuArtists()
)

/**
 * The artists a track menu opens, as the other track menus do: one artist is named by the cache or by the display
 * text (the entry reads « Go to artist » anyway). With several, the menu names those the cache knows; when it knows
 * none, the first one still opens under the generic entry. A track with no artist opens none.
 */
private fun QuickPick.menuArtists(): ImmutableList<MaigoMenuArtist> {
    val first = artistLinks.firstOrNull() ?: return persistentListOf()
    return if (artistLinks.size == 1) {
        persistentListOf(MaigoMenuArtist(first.id, first.name.ifEmpty { artists }))
    } else {
        artistLinks.filter { it.name.isNotEmpty() }
            .map { MaigoMenuArtist(it.id, it.name) }
            .ifEmpty { listOf(MaigoMenuArtist(first.id, artists)) }
            .toImmutableList()
    }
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
