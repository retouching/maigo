package party.maigo.music.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import party.maigo.music.core.database.search.SearchLimits
import party.maigo.music.core.database.search.SearchQueryBuilder

class SearchQueryBuilderTest {
    @Test
    fun `an empty query builds nothing`() {
        assertNull(SearchQueryBuilder.build("s", " 　 ", 10))
    }

    @Test
    fun `three characters or more use fts match with a quoted phrase`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "Beyoncé", 20))

        assertTrue(query.sql.contains("MATCH ?"))
        assertTrue(query.sql.contains("bm25(tracks_fts, 10.0, 5.0)"))
        assertTrue(query.sql.contains("bm25(albums_fts, 3.0, 5.0)"))
        assertTrue(query.sql.contains("bm25(artists_fts, 5.0)"))
        assertTrue(query.args.contains("\"beyonce\""))
        assertEquals(20, query.args.last())
    }

    @Test
    fun `user text is never concatenated into the sql`() {
        val hostile = "x\" OR 1=1; DROP TABLE tracks; --*'"
        val query = checkNotNull(SearchQueryBuilder.build("srv'1", hostile, 5))

        assertFalse(query.sql.contains("DROP"))
        assertFalse(query.sql.contains("srv'1"))
        assertFalse(query.sql.contains("OR 1=1"))
        assertTrue(query.args.contains("srv'1"))
    }

    @Test
    fun `quotes are doubled and operators stay inside the phrase`() {
        assertEquals("\"a\"\"b*c\"", SearchQueryBuilder.ftsPhrase("a\"b*c"))
        assertEquals("\"NOT AND OR NEAR\"", SearchQueryBuilder.ftsPhrase("NOT AND OR NEAR"))
    }

    @Test
    fun `characters are counted in code points for the trigram branch`() {
        // two characters, one of them outside the BMP: still the short branch
        val short = checkNotNull(SearchQueryBuilder.build("s", "𠮷野", 5))
        assertFalse(short.sql.contains("MATCH"))
        val long = checkNotNull(SearchQueryBuilder.build("s", "彗星ハ", 5))
        assertTrue(long.sql.contains("MATCH"))
    }

    @Test
    fun `short queries use an index range for the name prefix and escaped like for word starts`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "彗星", 7))

        assertFalse(query.sql.contains("MATCH"))
        assertTrue(query.sql.contains("t.title_norm >= ? AND t.title_norm < ?"))
        assertTrue(query.sql.contains("LIKE ? ESCAPE '\\'"))
        assertTrue(query.args.contains("彗星"))
        assertTrue(query.args.contains(checkNotNull(SearchQueryBuilder.upperBound("彗星"))))
        assertTrue(query.args.contains("% 彗星%"))
        assertEquals(7, query.args.last())
    }

    @Test
    fun `the prefix select has no like so the index can serve it`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "ab", 7))
        val prefixSelect = query.sql.split(" UNION ALL ").first()

        assertFalse(prefixSelect.contains("LIKE"))
    }

    @Test
    fun `like wildcards of the user are escaped`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "%_", 7))

        assertTrue(query.args.contains("% \\%\\_%"))
        assertTrue(query.args.contains("\\%\\_%"))
        // the range bounds are plain text, no wildcard involved
        assertTrue(query.args.contains("%_"))
    }

    @Test
    fun `the upper bound follows the utf-8 byte order`() {
        assertEquals("ac", SearchQueryBuilder.upperBound("ab"))
        assertEquals("\uE000", SearchQueryBuilder.upperBound("\uD7FF"))
        assertEquals("b", SearchQueryBuilder.upperBound("a"))
        val supplementary = checkNotNull(SearchQueryBuilder.upperBound("𠮷"))
        assertEquals(0x20BB8, supplementary.codePointAt(0))
        assertEquals("b", SearchQueryBuilder.upperBound("a\uDBFF\uDFFF"))
        assertNull(SearchQueryBuilder.upperBound("\uDBFF\uDFFF"))
    }

    @Test
    fun `a prefix of only U+10FFFF has a lower bound and no upper bound`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "\uDBFF\uDFFF", 5))

        assertTrue(query.sql.contains("t.title_norm >= ?"))
        assertFalse(query.sql.contains("t.title_norm < ?"))
        assertEquals(query.sql.count { it == '?' }, query.args.size)
    }

    @Test
    fun `a negative limit counts as zero`() {
        assertEquals(0, checkNotNull(SearchQueryBuilder.build("s", "gnu", -1)).args.last())
        assertEquals(0, checkNotNull(SearchQueryBuilder.build("s", "gn", -5)).args.last())
    }

    @Test
    fun `a trigram query reads only the healthy kinds`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "gnu", 5, setOf("album")))

        assertTrue(query.sql.contains("albums_fts"))
        assertFalse(query.sql.contains("tracks_fts"))
        assertFalse(query.sql.contains("artists_fts"))
        assertNull(SearchQueryBuilder.build("s", "gnu", 5, emptySet()))
        // a short query does not depend on the index
        assertTrue(checkNotNull(SearchQueryBuilder.build("s", "gn", 5, emptySet())).sql.contains("FROM tracks"))
    }

    @Test
    fun `ranking orders by exact, prefix, artist exact, other, then score, then kind and id`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "gnu", 5))

        assertTrue(query.sql.contains("ORDER BY rank, kind, id"))
        assertTrue(query.sql.contains("WHEN t.title_norm = ? THEN 0"))
        assertTrue(query.sql.contains("WHEN t.title_norm LIKE ? ESCAPE '\\' THEN 1000"))
        assertTrue(query.sql.contains("WHEN t.display_artist_norm = ? THEN 1500"))
        assertTrue(query.sql.contains("ELSE 2000 END + bm25(tracks_fts"))
        assertTrue(query.sql.contains("LIMIT ?"))
    }

    @Test
    fun `every placeholder has an argument`() {
        for (text in listOf("gnu", "ab", "a", "a\"b*c", "%_")) {
            val query = checkNotNull(SearchQueryBuilder.build("s", text, 5))
            assertEquals(query.sql.count { it == '?' }, query.args.size)
        }
    }

    @Test
    fun `per kind limits cut each kind before the union`() {
        val query =
            checkNotNull(SearchQueryBuilder.build("s", "Beyoncé", SearchLimits(tracks = 7, albums = 5, artists = 3)))

        // one limited subselect per kind: the three limits are bound, in the order of the kinds' selects
        assertEquals(3, Regex("LIMIT \\?").findAll(query.sql).count())
        assertEquals(listOf(7, 5, 3), query.args.filterIsInstance<Int>())
        assertFalse(query.sql.contains("7"))
    }

    @Test
    fun `short queries are limited per kind too`() {
        val query = checkNotNull(SearchQueryBuilder.build("s", "be", SearchLimits(tracks = 7, albums = 5, artists = 3)))

        assertEquals(3, Regex("LIMIT \\?").findAll(query.sql).count())
        assertEquals(listOf(7, 5, 3), query.args.filterIsInstance<Int>())
    }

    @Test
    fun `a kind without an index is left out of a limited trigram query`() {
        val query = checkNotNull(
            SearchQueryBuilder.build("s", "beyonce", SearchLimits(7, 5, 3), healthyKinds = setOf("artist"))
        )

        assertEquals(listOf(3), query.args.filterIsInstance<Int>())
    }
}
