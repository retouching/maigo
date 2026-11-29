package party.maigo.music.core.database

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.database.library.LibraryQuery
import party.maigo.music.core.database.library.LibraryQueryBuilder
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

/**
 * The sorts of the whole-cache lists are served by an index: SQLite never sorts every row of the server (with the
 * correlated columns computed for each) to read one page.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryQueryPlanTest {
    private lateinit var database: MaigoDatabase

    @Before
    fun setUp() {
        database = TestRows.inMemoryDatabase()
    }

    @After
    fun tearDown() = database.close()

    /** The plan of one page of [query], as the paging source reads it. */
    private fun plan(query: LibraryQuery): List<String> {
        val sql = "EXPLAIN QUERY PLAN SELECT * FROM (${query.sql}) LIMIT 50 OFFSET 0"
        return database.openHelper.readableDatabase.query(sql, query.args.toTypedArray()).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("detail"))) }
        }
    }

    private fun assertSortedByIndex(tab: LibraryTab, sort: LibrarySort, index: String) {
        val plan = plan(LibraryQueryBuilder.rows("s", tab, sort, LibraryFilters.None, source = null))
        assertFalse("$tab $sort sorts in a temporary tree: $plan", plan.any { "TEMP B-TREE" in it })
        assertTrue("$tab $sort does not use $index: $plan", plan.any { index in it })
    }

    @Test
    fun `album sorts read their index`() {
        assertSortedByIndex(LibraryTab.Albums, LibrarySort.AToZ, "index_albums_server_id_name_norm_id")
        assertSortedByIndex(LibraryTab.Albums, LibrarySort.RecentlyAdded, "index_albums_server_id_created_at_id")
        assertSortedByIndex(LibraryTab.Albums, LibrarySort.Year, "index_albums_server_id_year_name_norm_id")
    }

    @Test
    fun `track sorts read their index`() {
        assertSortedByIndex(LibraryTab.Tracks, LibrarySort.AToZ, "index_tracks_server_id_title_norm_id")
        assertSortedByIndex(LibraryTab.Tracks, LibrarySort.RecentlyAdded, "index_tracks_server_id_created_at_id")
        assertSortedByIndex(LibraryTab.Tracks, LibrarySort.Year, "index_tracks_server_id_year_title_norm_id")
    }

    @Test
    fun `artists read their name index`() {
        assertSortedByIndex(LibraryTab.Artists, LibrarySort.AToZ, "index_artists_server_id_name_norm_id")
    }
}
