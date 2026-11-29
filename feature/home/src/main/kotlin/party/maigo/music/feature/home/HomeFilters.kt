package party.maigo.music.feature.home

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.model.library.MenuTarget

/**
 * What a chip keeps. Albums: the album tiles, the category tiles and every album section (decades included, they
 * open the albums of a decade). Playlists: the playlist tiles. Artists: the artists section.
 */
internal fun HomeUiContent.Loaded.filteredBy(filter: HomeFilter): HomeUiContent.Loaded = when (filter) {
    HomeFilter.All -> this
    HomeFilter.Albums -> copy(
        tileRows = tileRows.flatten().filterNot { it === HomeTileUi.Favorites || it.isPlaylist() }.inRows(),
        artists = persistentListOf()
    )
    HomeFilter.Playlists -> HomeUiContent.Loaded(
        tileRows = tileRows.flatten().filter { it.isPlaylist() }.inRows(),
        recent = persistentListOf(),
        frequent = persistentListOf(),
        newest = persistentListOf(),
        random = persistentListOf(),
        artists = persistentListOf(),
        decades = persistentListOf(),
        genreRows = persistentListOf()
    )
    HomeFilter.Artists -> HomeUiContent.Loaded(
        tileRows = persistentListOf(),
        recent = persistentListOf(),
        frequent = persistentListOf(),
        newest = persistentListOf(),
        random = persistentListOf(),
        artists = artists,
        decades = persistentListOf(),
        genreRows = persistentListOf()
    )
}

/**
 * The chips to show: [HomeFilter.All] always, the others only when their filter keeps something. The fixed decades
 * do not count, they would keep the albums chip alive on a home with no album.
 */
internal fun HomeUiContent.Loaded.availableFilters(): ImmutableList<HomeFilter> =
    HomeFilter.entries.filter { it == HomeFilter.All || filteredBy(it).hasItems() }.toImmutableList()

private fun HomeUiContent.Loaded.hasItems() = tileRows.isNotEmpty() ||
    recent.isNotEmpty() ||
    frequent.isNotEmpty() ||
    newest.isNotEmpty() ||
    random.isNotEmpty() ||
    artists.isNotEmpty() ||
    genreRows.isNotEmpty()

private fun HomeTileUi.isPlaylist() = this is HomeTileUi.Media && menu is MenuTarget.Playlist

internal fun List<HomeTileUi>.inRows(): ImmutableList<ImmutableList<HomeTileUi>> =
    chunked(TILES_PER_ROW).map { it.toImmutableList() }.toImmutableList()
