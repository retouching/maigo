package party.maigo.music.core.database

import android.database.Cursor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.database.TestRows.album
import party.maigo.music.core.database.TestRows.artist
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.TestRows.track
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.StorageDao
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PinKind
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

@RunWith(RobolectricTestRunner::class)
class StorageDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: StorageDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.storageDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    /** One row in every per-server catalog table of [server]. */
    private suspend fun fillCatalog(server: String) {
        database.catalogDao().upsertArtists(listOf(artist(server, "ar1")))
        database.catalogDao().upsertAlbums(listOf(album(server, "al1")))
        database.catalogDao().upsertTracks(listOf(track(server, "t1")))
        database.catalogDao().upsertGenres(listOf(GenreEntity(server, "Rock", 4, 40)))
        database.catalogDao().replaceTrackLinks(
            server,
            listOf("t1"),
            listOf(TrackArtistEntity(server, "t1", "ar1", "artist", 0)),
            listOf(TrackGenreEntity(server, "t1", "Rock"))
        )
        database.catalogDao().replaceAlbumLinks(
            server,
            listOf("al1"),
            listOf(AlbumArtistEntity(server, "al1", "ar1", "albumartist", 0)),
            listOf(AlbumGenreEntity(server, "al1", "Rock"))
        )
        database.playlistDao().replacePlaylist(
            PlaylistEntity(server, "p1", "Mix", null, false, 1, 1000, null, null, 1),
            listOf(PlaylistTrackEntity(server, "p1", 0, "t1"))
        )
        database.homeDao().replaceList(
            server,
            "recent",
            1,
            emptyList(),
            listOf(HomeListEntryEntity(server, "recent", 0, "al1"))
        )
        database.pageDao().replaceEntries(server, "album:al1", listOf("t1"), 1, 1, true)
    }

    /** Per-server tables kept by a cache clear. */
    private val kept = setOf("servers", "pins", "outbox", "recent_searches")

    private fun tables(): List<String> = database.openHelper.readableDatabase
        .query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { it.strings() }
        .filter { !it.startsWith("sqlite_") && !it.startsWith("android_") && !it.startsWith("room_") }
        .filter { it !in kept }

    private fun Cursor.strings(): List<String> = buildList { while (moveToNext()) add(getString(0)) }

    private fun rows(table: String, server: String): Int = database.openHelper.readableDatabase
        .query("SELECT COUNT(*) FROM $table WHERE server_id = ?", arrayOf(server))
        .use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    @Test
    fun `the fixture fills every catalog table, so the clear below covers all of them`() = runTest {
        fillCatalog("a")

        val empty = tables().filter { rows(it, "a") == 0 }

        assertTrue("tables the clear test does not fill: $empty", empty.isEmpty())
    }

    @Test
    fun `clearing the catalog empties every catalog table of the server and none of the other`() = runTest {
        fillCatalog("a")
        fillCatalog("b")

        dao.clearCatalog("a")

        tables().forEach {
            assertEquals("$it of a", 0, rows(it, "a"))
            assertEquals("$it of b", 1, rows(it, "b"))
        }
    }

    @Test
    fun `pins, pending favorites, recent searches and the server survive the clear`() = runTest {
        fillCatalog("a")
        val pin = PinEntity("a", PinKind.ALBUM, "al1", "Name", "Sub", "cover-1", 5)
        database.pinDao().pin(pin)
        database.outboxDao().starOptimistically("a", StarKind.ALBUM, "al1", true, 7)
        database.recentSearchDao().record("a", "Query", "query", 9)

        dao.clearCatalog("a")

        assertEquals(listOf(pin), database.pinDao().observePins("a").first())
        assertEquals(1, database.outboxDao().pending("a").size)
        assertEquals(1, database.recentSearchDao().observe("a").first().size)
        assertTrue(database.serverDao().exists("a"))
        assertEquals(0, rows("albums", "a"))
    }

    @Test
    fun `a pending favorite still wins when the cleared page is written again`() = runTest {
        fillCatalog("a")
        database.outboxDao().starOptimistically("a", StarKind.ALBUM, "al1", true, 7)

        dao.clearCatalog("a")
        database.homeDao().replaceList(
            "a",
            "recent",
            20,
            listOf(AlbumWrite(album("a", "al1"), emptyList(), emptyList(), emptyList())),
            listOf(HomeListEntryEntity("a", "recent", 0, "al1"))
        )

        assertEquals(true, database.outboxDao().line("a", StarKind.ALBUM, "al1")?.starred)
        assertTrue(database.catalogDao().getAlbums("a").single().starredAt != null)
    }

    @Test
    fun `no fetch stamp is left pointing at the deleted entries`() = runTest {
        fillCatalog("a")

        dao.clearCatalog("a")

        assertEquals(null, database.pageDao().fetch("a", "album:al1"))
        assertEquals(emptyList<String>(), database.pageDao().entryIds("a", "album:al1"))
        assertEquals(0, rows("home_lists", "a"))
    }

    @Test
    fun `a library part loaded after the clear is refused, so no stamp points at missing rows`() = runTest {
        database.pageDao().replaceEntries("a", "library:albums:newest", listOf("al1"), 1, 1, false)

        dao.clearCatalog("a")
        val written = database.pageDao().appendEntries("a", "library:albums:newest", 1, listOf("al2"), 2, false)

        assertEquals(false, written)
        assertEquals(0, rows("page_fetches", "a"))
        assertEquals(0, rows("page_entries", "a"))
    }

    @Test
    fun `a page written after the clear is whole again, stamp and rows together`() = runTest {
        fillCatalog("a")

        dao.clearCatalog("a")
        database.pageDao().replaceEntries("a", "favorites", listOf("al1"), 50, 1, true)

        assertEquals(50L, database.pageDao().fetch("a", "favorites")?.fetchedAt)
        assertEquals(listOf("al1"), database.pageDao().entryIds("a", "favorites"))
        assertEquals(0, rows("albums", "a"))
    }

    @Test
    fun `clearing an unknown server changes nothing`() = runTest {
        fillCatalog("a")

        dao.clearCatalog("nobody")

        tables().forEach { assertEquals(it, 1, rows(it, "a")) }
    }

    @Test
    fun `the used bytes are the pages in use, not the free ones`() = runTest {
        val before = dao.usedBytes()
        (1..300).forEach { database.catalogDao().upsertTracks(listOf(track("a", "t$it"))) }
        val full = dao.usedBytes()
        dao.clearCatalog("a")
        val cleared = dao.usedBytes()

        assertTrue(before > 0)
        assertTrue(full > before)
        assertTrue("freed pages are not counted: $cleared vs $full", cleared < full)
    }
}
