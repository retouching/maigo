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

private fun HomeTileUi.isPlaylist() = this is HomeTileUi.Media && menu is MenuTarget.Playlist

internal fun List<HomeTileUi>.inRows(): ImmutableList<ImmutableList<HomeTileUi>> =
    chunked(TILES_PER_ROW).map { it.toImmutableList() }.toImmutableList()
