package party.maigo.music.feature.home

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * What a chip keeps. Albums: every album section (decades included, they open the albums of a decade) but not the
 * tracks grid. Artists: the artists section. The home shows no playlist, so there is no playlists chip.
 */
internal fun HomeUiContent.Loaded.filteredBy(filter: HomeFilter): HomeUiContent.Loaded = when (filter) {
    HomeFilter.All -> this
    HomeFilter.Albums -> copy(
        tileRows = persistentListOf(),
        artists = persistentListOf()
    )
    HomeFilter.Artists -> HomeUiContent.Loaded(
        tileRows = persistentListOf(),
        recent = persistentListOf(),
        latest = persistentListOf(),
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
    latest.isNotEmpty() ||
    newest.isNotEmpty() ||
    random.isNotEmpty() ||
    artists.isNotEmpty() ||
    genreRows.isNotEmpty()

internal fun List<HomeTileUi>.inRows(): ImmutableList<ImmutableList<HomeTileUi>> =
    chunked(TILES_PER_ROW).map { it.toImmutableList() }.toImmutableList()
