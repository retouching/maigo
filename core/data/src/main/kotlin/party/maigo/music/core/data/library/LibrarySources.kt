package party.maigo.music.core.data.library

import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.library.LibrarySource
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.network.AlbumListQuery

/** The server call that fills one part of a library list. [paged] calls take an offset; the others answer whole. */
internal sealed interface SourceCall {
    val paged: Boolean

    data class AlbumList(val query: AlbumListQuery) : SourceCall {
        override val paged get() = true
    }

    data class SongsByGenre(val genre: String) : SourceCall {
        override val paged get() = true
    }

    /** The empty `search3`, song by song in the server's order. */
    data object AllSongs : SourceCall {
        override val paged get() = true
    }

    /** The songs of `getStarred2`. */
    data object StarredSongs : SourceCall {
        override val paged get() = false
    }

    data object Artists : SourceCall {
        override val paged get() = false
    }

    data object Playlists : SourceCall {
        override val paged get() = false
    }
}

/** One part of a list: its page key (`page_fetches`, `page_entries`) and the call that loads it. */
internal data class SourcePart(val key: String, val call: SourceCall) {
    /** The part lists every favorite of its kind: once complete, the stars it does not list are cleared. */
    val clearsStars: Boolean
        get() = call == SourceCall.StarredSongs || (call as? SourceCall.AlbumList)?.query == AlbumListQuery.Starred
}

/**
 * What a library list reads: its [parts], loaded one after the other, and the [source] Room reads them through.
 * [sort] and [filters] are those the tab offers. [serverSorted]: the server list already follows the sort (unfiltered
 * albums), so it is read in its order and only loads as the list scrolls. Any other source is read in arrival order
 * while incomplete, loads to its end in the background, and takes the local sort once complete ([sourceFor]).
 */
internal data class LibraryPlan(
    val tab: LibraryTab,
    val sort: LibrarySort,
    val filters: LibraryFilters,
    val parts: List<SourcePart>,
    val source: LibrarySource,
    val serverSorted: Boolean = false
) {
    val keys: List<String> get() = parts.map { it.key }

    /** The source to read while the list is [complete] or not. */
    fun sourceFor(complete: Boolean): LibrarySource = source.copy(inSourceOrder = serverSorted || !complete)
}

/**
 * Which server lists fill a library list. Pure. The server filters on one thing at most, so a single kind of filter is
 * the source and Room applies the others and the sort:
 * - albums without filter: the server list of the sort (`alphabeticalByName`, `newest`, `byYear` from next year down
 *   to 0), read in the server's order;
 * - albums with filters: the chosen genres (`byGenre`, one key each), else the chosen decades (`byYear` per range),
 *   else the starred albums;
 * - favorites alone (starred albums or `getStarred2` songs): Room reads every starred row of the cache, so a star given
 *   since the fetch shows at once, and the complete answer clears the stars the server no longer has;
 * - tracks: the songs of the chosen genres, else the starred songs when « Favorites only » is on, else every song
 *   (empty `search3`);
 * - artists and playlists: their whole list, in one call.
 */
internal object LibrarySources {
    private const val ALBUMS = "albums"
    private const val TRACKS = "tracks"

    /** The keys of the unfiltered album lists: one fetched to its end with no entry means an empty library. */
    val unfilteredAlbumKeys: List<String> = listOf("alphabetical", "newest", "year").map { PageKey.library(ALBUMS, it) }

    fun plan(tab: LibraryTab, sort: LibrarySort, filters: LibraryFilters, currentYear: Int): LibraryPlan {
        val kept = filters.forTab(tab)
        val sorted = tab.supported(sort)
        val genres = kept.genres.sorted()
        val decades = kept.decades.sortedByDescending { it.first }
        val serverSorted = tab == LibraryTab.Albums && !kept.isActive
        val (parts, source) = when (tab) {
            LibraryTab.Albums -> albums(sorted, kept, genres, decades, currentYear)
            LibraryTab.Tracks -> tracks(kept, genres)
            LibraryTab.Artists -> whole(PageKey.LIBRARY_ARTISTS, SourceCall.Artists)
            LibraryTab.Playlists -> whole(PageKey.LIBRARY_PLAYLISTS, SourceCall.Playlists)
        }
        return LibraryPlan(tab, sorted, kept, parts, source, serverSorted)
    }

    private fun albums(
        sort: LibrarySort,
        filters: LibraryFilters,
        genres: List<String>,
        decades: List<Decade>,
        currentYear: Int
    ): Pair<List<SourcePart>, LibrarySource> = when {
        genres.isNotEmpty() -> genres.map { album("genre:$it", AlbumListQuery.ByGenre(it)) }.let { parts ->
            parts to LibrarySource(parts.map { it.key }, coversGenres = true)
        }
        decades.isNotEmpty() -> decades.map { decade ->
            album("decade:${decade.key}", AlbumListQuery.ByYear(decade.last ?: (currentYear + 1), decade.first))
        }.let { parts -> parts to LibrarySource(parts.map { it.key }, coversDecades = true) }
        filters.favoritesOnly -> album("starred", AlbumListQuery.Starred).let {
            listOf(it) to LibrarySource(listOf(it.key), starsFromCache = true)
        }
        else -> {
            val part = when (sort) {
                LibrarySort.AToZ -> album("alphabetical", AlbumListQuery.AlphabeticalByName)
                LibrarySort.RecentlyAdded -> album("newest", AlbumListQuery.Newest)
                LibrarySort.Year -> album("year", AlbumListQuery.ByYear(currentYear + 1, 0))
            }
            listOf(part) to LibrarySource(listOf(part.key))
        }
    }

    private fun tracks(filters: LibraryFilters, genres: List<String>): Pair<List<SourcePart>, LibrarySource> = when {
        genres.isNotEmpty() -> genres.map {
            SourcePart(PageKey.library(TRACKS, "genre:$it"), SourceCall.SongsByGenre(it))
        }
            .let { parts -> parts to LibrarySource(parts.map { it.key }, coversGenres = true) }
        filters.favoritesOnly -> SourcePart(PageKey.library(TRACKS, "starred"), SourceCall.StarredSongs).let {
            listOf(it) to LibrarySource(listOf(it.key), starsFromCache = true)
        }
        else -> whole(PageKey.library(TRACKS, "all"), SourceCall.AllSongs)
    }

    private fun album(source: String, query: AlbumListQuery) =
        SourcePart(PageKey.library(ALBUMS, source), SourceCall.AlbumList(query))

    private fun whole(key: String, call: SourceCall) = listOf(SourcePart(key, call)) to LibrarySource(listOf(key))
}
