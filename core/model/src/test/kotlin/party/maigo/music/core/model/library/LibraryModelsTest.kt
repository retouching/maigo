package party.maigo.music.core.model.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.detail.TrackItem

class LibraryModelsTest {
    @Test
    fun `albums and tracks offer every sort, artists and playlists only A to Z`() {
        assertEquals(listOf(LibrarySort.AToZ, LibrarySort.RecentlyAdded, LibrarySort.Year), LibraryTab.Albums.sorts)
        assertEquals(LibraryTab.Albums.sorts, LibraryTab.Tracks.sorts)
        assertEquals(listOf(LibrarySort.AToZ), LibraryTab.Artists.sorts)
        assertEquals(listOf(LibrarySort.AToZ), LibraryTab.Playlists.sorts)
        assertEquals(LibrarySort.AToZ, LibraryTab.Artists.supported(LibrarySort.Year))
        assertEquals(LibrarySort.Year, LibraryTab.Albums.supported(LibrarySort.Year))
    }

    @Test
    fun `each decade covers its years, unknown years in none`() {
        assertTrue(Decade.From2020.contains(2020))
        assertTrue(Decade.From2020.contains(2031))
        assertFalse(Decade.From2020.contains(2019))
        assertTrue(Decade.Y2010s.contains(2010))
        assertTrue(Decade.Y2010s.contains(2019))
        assertFalse(Decade.Y2010s.contains(2020))
        assertTrue(Decade.Y2000s.contains(2005))
        assertTrue(Decade.Before2000.contains(1999))
        assertTrue(Decade.Before2000.contains(1))
        assertFalse(Decade.Before2000.contains(2000))
        assertTrue(Decade.Exact(1990).contains(1990))
        assertTrue(Decade.Exact(1990).contains(1999))
        assertFalse(Decade.Exact(1990).contains(2000))
        Decade.Choices.forEach { decade ->
            assertFalse(decade.contains(null))
            assertFalse(decade.contains(0))
        }
    }

    @Test
    fun `a decade is found again from its key`() {
        (Decade.Choices + Decade.Exact(1990)).forEach { assertEquals(it, Decade.fromKey(it.key)) }
        assertEquals(listOf("from2020", "2010s", "2000s", "before2000"), Decade.Choices.map { it.key })
        assertEquals("exact1990", Decade.Exact(1990).key)
        assertNull(Decade.fromKey("exactabc"))
        assertNull(Decade.fromKey("1980s"))
    }

    @Test
    fun `the active filters are counted one per value`() {
        assertEquals(0, LibraryFilters.None.activeCount)
        assertFalse(LibraryFilters.None.isActive)
        val filters = LibraryFilters(
            favoritesOnly = true,
            decades = setOf(Decade.Y2010s, Decade.Before2000),
            genres = setOf("Rock")
        )
        assertEquals(4, filters.activeCount)
        assertTrue(filters.isActive)
    }

    @Test
    fun `each tab keeps only the filters it offers`() {
        val filters = LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2010s), genres = setOf("Rock"))

        assertEquals(filters, filters.forTab(LibraryTab.Albums))
        assertEquals(filters, filters.forTab(LibraryTab.Tracks))
        assertEquals(LibraryFilters(favoritesOnly = true, genres = setOf("Rock")), filters.forTab(LibraryTab.Artists))
        assertEquals(LibraryFilters.None, filters.forTab(LibraryTab.Playlists))
    }

    @Test
    fun `each row has a key of its kind for the lazy lists`() {
        assertEquals("album-a1", AlbumItem("a1", "Name", "Artist", null, null, null, favorite = false).key)
        assertEquals("artist-r1", ArtistItem("r1", "Name", 2, null, favorite = false).key)
        assertEquals("playlist-p1", PlaylistItem("p1", "Name", null, 3, null).key)
        val track = TrackItem("t1", "Title", null, emptyList(), "", false, 1, false, null, null)
        assertEquals("track-t1", LibraryTrackItem(track).key)
        assertEquals("t1", LibraryTrackItem(track).id)
    }
}
