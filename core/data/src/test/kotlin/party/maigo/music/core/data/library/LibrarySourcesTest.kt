package party.maigo.music.core.data.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.network.AlbumListQuery

class LibrarySourcesTest {
    private val year = 2026

    private fun plan(
        tab: LibraryTab,
        sort: LibrarySort = LibrarySort.AToZ,
        filters: LibraryFilters = LibraryFilters.None
    ) = LibrarySources.plan(tab, sort, filters, year)

    @Test
    fun `unfiltered albums follow the server list of the sort, read by position`() {
        val aToZ = plan(LibraryTab.Albums, LibrarySort.AToZ)
        val recent = plan(LibraryTab.Albums, LibrarySort.RecentlyAdded)
        val byYear = plan(LibraryTab.Albums, LibrarySort.Year)

        assertEquals(
            listOf(SourcePart("library:albums:alphabetical", SourceCall.AlbumList(AlbumListQuery.AlphabeticalByName))),
            aToZ.parts
        )
        assertEquals(
            listOf(SourcePart("library:albums:newest", SourceCall.AlbumList(AlbumListQuery.Newest))),
            recent.parts
        )
        assertEquals(
            listOf(SourcePart("library:albums:year", SourceCall.AlbumList(AlbumListQuery.ByYear(2027, 0)))),
            byYear.parts
        )
        listOf(aToZ, recent, byYear).forEach {
            assertTrue(it.serverSorted)
            assertTrue(it.sourceFor(complete = true).inSourceOrder)
            assertTrue(it.sourceFor(complete = false).inSourceOrder)
        }
        assertEquals(
            listOf("library:albums:alphabetical", "library:albums:newest", "library:albums:year"),
            LibrarySources.unfilteredAlbumKeys
        )
    }

    @Test
    fun `filtered albums take the genres first, one key per genre in a stable order`() {
        val plan = plan(
            LibraryTab.Albums,
            LibrarySort.Year,
            LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2010s), genres = setOf("Rock", "Jazz"))
        )

        assertEquals(
            listOf(
                SourcePart("library:albums:genre:Jazz", SourceCall.AlbumList(AlbumListQuery.ByGenre("Jazz"))),
                SourcePart("library:albums:genre:Rock", SourceCall.AlbumList(AlbumListQuery.ByGenre("Rock")))
            ),
            plan.parts
        )
        assertFalse(plan.serverSorted)
        assertTrue(plan.sourceFor(complete = false).inSourceOrder)
        assertFalse(plan.sourceFor(complete = true).inSourceOrder)
        assertTrue(plan.source.coversGenres)
        assertFalse(plan.source.coversDecades)
    }

    @Test
    fun `without a genre, the decades are the source, newest first`() {
        val plan = plan(
            LibraryTab.Albums,
            filters = LibraryFilters(
                favoritesOnly = true,
                decades = setOf(Decade.Before2000, Decade.From2020, Decade.Exact(1990))
            )
        )

        assertEquals(
            listOf(
                SourcePart("library:albums:decade:from2020", SourceCall.AlbumList(AlbumListQuery.ByYear(2027, 2020))),
                SourcePart("library:albums:decade:exact1990", SourceCall.AlbumList(AlbumListQuery.ByYear(1999, 1990))),
                SourcePart("library:albums:decade:before2000", SourceCall.AlbumList(AlbumListQuery.ByYear(1999, 1)))
            ),
            plan.parts
        )
        assertTrue(plan.source.coversDecades)
        assertFalse(plan.source.coversGenres)
    }

    @Test
    fun `favorites alone use the starred albums`() {
        val plan = plan(LibraryTab.Albums, LibrarySort.RecentlyAdded, LibraryFilters(favoritesOnly = true))

        assertEquals(
            listOf(SourcePart("library:albums:starred", SourceCall.AlbumList(AlbumListQuery.Starred))),
            plan.parts
        )
        assertFalse(plan.serverSorted)
        assertTrue(plan.source.starsFromCache)
        assertTrue(plan.parts.single().clearsStars)
    }

    @Test
    fun `tracks come by genre, then from the favorites, else from the whole song list`() {
        assertEquals(
            listOf(SourcePart("library:tracks:genre:Pop", SourceCall.SongsByGenre("Pop"))),
            plan(LibraryTab.Tracks, filters = LibraryFilters(favoritesOnly = true, genres = setOf("Pop"))).parts
        )
        assertEquals(
            listOf(SourcePart("library:tracks:starred", SourceCall.StarredSongs)),
            plan(
                LibraryTab.Tracks,
                filters = LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2000s))
            ).parts
        )
        val all = plan(LibraryTab.Tracks, LibrarySort.Year, LibraryFilters(decades = setOf(Decade.Y2000s)))
        assertEquals(listOf(SourcePart("library:tracks:all", SourceCall.AllSongs)), all.parts)
        assertFalse(all.serverSorted)
        assertFalse(all.source.coversDecades)
        assertFalse(all.source.starsFromCache)
        assertFalse(all.parts.single().clearsStars)
        val starred = plan(LibraryTab.Tracks, filters = LibraryFilters(favoritesOnly = true))
        assertTrue(starred.source.starsFromCache)
        assertTrue(starred.parts.single().clearsStars)
        // With a genre, the genre lists are the source: a fresh star outside them shows once they are loaded.
        val genre = plan(LibraryTab.Tracks, filters = LibraryFilters(favoritesOnly = true, genres = setOf("Pop")))
        assertFalse(genre.source.starsFromCache)
    }

    @Test
    fun `artists and playlists load their whole list once whatever the filters`() {
        val artists = plan(LibraryTab.Artists, filters = LibraryFilters(favoritesOnly = true, genres = setOf("Pop")))
        val playlists = plan(LibraryTab.Playlists, filters = LibraryFilters(favoritesOnly = true))

        assertEquals(listOf(SourcePart("library:artists", SourceCall.Artists)), artists.parts)
        assertFalse(artists.source.coversGenres)
        assertEquals(listOf(SourcePart("library:playlists", SourceCall.Playlists)), playlists.parts)
        assertFalse(SourceCall.Artists.paged)
        assertFalse(SourceCall.Playlists.paged)
        assertFalse(SourceCall.StarredSongs.paged)
        assertTrue(SourceCall.AllSongs.paged)
        assertTrue(SourceCall.SongsByGenre("x").paged)
        assertTrue(SourceCall.AlbumList(AlbumListQuery.Newest).paged)
    }

    @Test
    fun `the plan only keeps the filters of the tab`() {
        val plan = plan(LibraryTab.Artists, LibrarySort.Year, LibraryFilters(decades = setOf(Decade.Y2010s)))

        assertEquals(LibraryFilters.None, plan.filters)
        assertEquals(LibrarySort.AToZ, plan.sort)
    }
}
