package party.maigo.music.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import party.maigo.music.core.database.library.LibraryQueryBuilder
import party.maigo.music.core.database.library.LibrarySource
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

class LibraryQueryBuilderTest {
    private val none = LibraryFilters.None

    @Test
    fun `the whole cache of the server is read without any page entry`() {
        val query = LibraryQueryBuilder.rows("s", LibraryTab.Albums, LibrarySort.AToZ, none, source = null)

        assertFalse(query.sql.contains("page_entries"))
        assertTrue(query.sql.contains("FROM albums AS a"))
        assertTrue(query.sql.contains("WHERE a.server_id = ?"))
        assertTrue(query.sql.endsWith("ORDER BY a.name_norm, a.id"))
        assertEquals(listOf<Any>("s"), query.args)
    }

    @Test
    fun `a source read in server order joins its one key and sorts by position`() {
        val source = LibrarySource(listOf("library:albums:newest"), inSourceOrder = true)

        val query = LibraryQueryBuilder.rows("s", LibraryTab.Albums, LibrarySort.RecentlyAdded, none, source)

        assertTrue(query.sql.contains("JOIN page_entries AS e ON e.server_id = a.server_id AND e.item_id = a.id"))
        assertTrue(query.sql.contains("e.page_key = ?"))
        assertTrue(query.sql.endsWith("ORDER BY e.position, a.id"))
        assertEquals(listOf<Any>("library:albums:newest", "s"), query.args)
    }

    @Test
    fun `several keys are read once each, without duplicates, with the sort in Room`() {
        val source = LibrarySource(listOf("k1", "k2"), coversGenres = true)

        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Albums,
            LibrarySort.RecentlyAdded,
            LibraryFilters(genres = setOf("Rock", "Jazz")),
            source
        )

        assertFalse(query.sql.contains("JOIN page_entries"))
        assertTrue(
            query.sql.contains("a.id IN (SELECT item_id FROM page_entries WHERE server_id = ? AND page_key IN (?, ?))")
        )
        // The source already holds the chosen genres: no second genre test in Room.
        assertFalse(query.sql.contains("album_genres"))
        assertTrue(query.sql.endsWith("ORDER BY a.created_at DESC, a.id DESC"))
        assertEquals(listOf<Any>("s", "s", "k1", "k2"), query.args)
    }

    @Test
    fun `filters are bound as arguments, never written into the sql`() {
        val hostile = "Rock'); DROP TABLE albums; --"

        val query = LibraryQueryBuilder.rows(
            "srv'1",
            LibraryTab.Albums,
            LibrarySort.Year,
            LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2010s), genres = setOf(hostile)),
            source = null
        )

        assertFalse(query.sql.contains("DROP"))
        assertFalse(query.sql.contains("srv'1"))
        assertTrue(query.sql.contains("a.starred_at IS NOT NULL"))
        assertTrue(query.sql.contains("(a.year >= ? AND a.year <= ?)"))
        assertTrue(
            query.sql.contains(
                "EXISTS (SELECT 1 FROM album_genres AS g WHERE g.server_id = a.server_id AND g.owner_id = a.id " +
                    "AND g.genre_id IN (?))"
            )
        )
        assertTrue(query.sql.endsWith("ORDER BY a.year DESC, a.name_norm, a.id"))
        assertEquals(listOf<Any>("srv'1", 2010, 2019, hostile), query.args)
    }

    @Test
    fun `decades are joined with OR, open ends have one bound, and the order is stable`() {
        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Tracks,
            LibrarySort.AToZ,
            LibraryFilters(decades = setOf(Decade.Before2000, Decade.From2020)),
            source = null
        )

        assertTrue(query.sql.contains("((t.year >= ?) OR (t.year >= ? AND t.year <= ?))"))
        assertEquals(listOf<Any>("s", 2020, 1, 1999), query.args)
    }

    @Test
    fun `a decade source skips the year test in Room but keeps the favorites test`() {
        val source = LibrarySource(listOf("k"), coversDecades = true)

        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Albums,
            LibrarySort.AToZ,
            LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2000s)),
            source
        )

        assertFalse(query.sql.contains("a.year >="))
        assertTrue(query.sql.contains("a.starred_at IS NOT NULL"))
    }

    @Test
    fun `tracks sort by title, date added or year and read their artists and cover`() {
        val aToZ = LibraryQueryBuilder.rows("s", LibraryTab.Tracks, LibrarySort.AToZ, none, null)
        val recent = LibraryQueryBuilder.rows("s", LibraryTab.Tracks, LibrarySort.RecentlyAdded, none, null)
        val year = LibraryQueryBuilder.rows("s", LibraryTab.Tracks, LibrarySort.Year, none, null)

        assertTrue(aToZ.sql.endsWith("ORDER BY t.title_norm, t.id"))
        assertTrue(recent.sql.endsWith("ORDER BY t.created_at DESC, t.id DESC"))
        assertTrue(year.sql.endsWith("ORDER BY t.year DESC, t.title_norm, t.id"))
        assertTrue(aToZ.sql.contains("FROM track_artists AS ta"))
        assertTrue(aToZ.sql.contains("COALESCE(t.cover_art_id"))
        val genre = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Tracks,
            LibrarySort.AToZ,
            LibraryFilters(genres = setOf("Pop")),
            null
        )
        assertTrue(genre.sql.contains("FROM track_genres AS g WHERE g.server_id = t.server_id AND g.owner_id = t.id"))
    }

    @Test
    fun `artists go through their cached albums for a genre and ignore decades`() {
        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Artists,
            LibrarySort.Year,
            LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2010s), genres = setOf("Pop")),
            source = null
        )

        assertTrue(query.sql.contains("FROM artists AS ar"))
        assertTrue(query.sql.contains("ar.starred_at IS NOT NULL"))
        assertTrue(query.sql.contains("FROM album_artists AS aa JOIN album_genres AS g"))
        assertFalse(query.sql.contains("year"))
        assertTrue(query.sql.endsWith("ORDER BY ar.name_norm, ar.id"))
        assertEquals(listOf<Any>("s", "Pop"), query.args)
    }

    @Test
    fun `playlists have no filter and sort by name then id`() {
        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Playlists,
            LibrarySort.RecentlyAdded,
            LibraryFilters(favoritesOnly = true, genres = setOf("Pop")),
            source = null
        )

        assertTrue(query.sql.contains("FROM playlists AS p"))
        assertFalse(query.sql.contains("starred_at"))
        assertFalse(query.sql.contains("genre"))
        assertTrue(query.sql.endsWith("ORDER BY p.name COLLATE NOCASE, p.id"))
        assertEquals(listOf<Any>("s"), query.args)
    }

    @Test
    fun `the count reads the same rows`() {
        val filters = LibraryFilters(favoritesOnly = true, genres = setOf("Rock"))
        val rows = LibraryQueryBuilder.rows("s", LibraryTab.Albums, LibrarySort.AToZ, filters, null)

        val count = LibraryQueryBuilder.count("s", LibraryTab.Albums, filters, null)

        assertTrue(count.sql.startsWith("SELECT COUNT(*) FROM ("))
        assertTrue(count.sql.contains("a.starred_at IS NOT NULL"))
        assertEquals(rows.args, count.args)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a source has at least one key`() {
        LibrarySource(emptyList())
    }

    @Test
    fun `several keys read in arrival order follow the keys, then the position in each`() {
        val source = LibrarySource(listOf("k1", "k2"), inSourceOrder = true, coversGenres = true)

        val query = LibraryQueryBuilder.rows("s", LibraryTab.Tracks, LibrarySort.Year, LibraryFilters.None, source)

        assertTrue(
            query.sql.contains(
                "JOIN (SELECT item_id, MIN((CASE page_key WHEN ? THEN 0 WHEN ? THEN 1 END) * 1000000000 + position) " +
                    "AS position FROM page_entries WHERE server_id = ? AND page_key IN (?, ?) GROUP BY item_id) " +
                    "AS e ON e.item_id = t.id"
            )
        )
        assertFalse(query.sql.contains("LEFT JOIN"))
        assertTrue(query.sql.endsWith("ORDER BY e.position, t.id"))
        assertEquals(listOf<Any>("k1", "k2", "s", "k1", "k2", "s"), query.args)
    }

    @Test
    fun `favorites read from the cache take every starred row, listed ones first while loading`() {
        val favorites = LibraryFilters(favoritesOnly = true)
        val loading = LibrarySource(listOf("k"), inSourceOrder = true, starsFromCache = true)
        val complete = LibrarySource(listOf("k"), starsFromCache = true)

        val first = LibraryQueryBuilder.rows("s", LibraryTab.Albums, LibrarySort.AToZ, favorites, loading)
        val then = LibraryQueryBuilder.rows("s", LibraryTab.Albums, LibrarySort.AToZ, favorites, complete)

        assertTrue(first.sql.contains("LEFT JOIN page_entries AS e ON e.server_id = a.server_id AND e.item_id = a.id"))
        assertTrue(first.sql.contains("a.starred_at IS NOT NULL"))
        assertTrue(first.sql.endsWith("ORDER BY e.position IS NULL, e.position, a.id"))
        assertEquals(listOf<Any>("k", "s"), first.args)
        assertFalse(then.sql.contains("page_entries"))
        assertTrue(then.sql.contains("a.starred_at IS NOT NULL"))
        assertTrue(then.sql.endsWith("ORDER BY a.name_norm, a.id"))
        assertEquals(listOf<Any>("s"), then.args)
    }
}
