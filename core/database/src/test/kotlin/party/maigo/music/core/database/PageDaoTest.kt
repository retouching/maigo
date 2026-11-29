package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.dao.HolderPageDao
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PageKey

@RunWith(RobolectricTestRunner::class)
class PageDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: PageDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.pageDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `page keys are stable texts`() {
        assertEquals("album:al1", PageKey.album("al1"))
        assertEquals("artist:ar1", PageKey.artist("ar1"))
        assertEquals("playlist:p1", PageKey.playlist("p1"))
        assertEquals("favorites", PageKey.FAVORITES)
        assertEquals("home:artists", PageKey.HOME_ARTISTS)
        assertEquals("library:albums:newest", PageKey.library("albums", "newest"))
        assertTrue(PageKey.library("albums", "newest").startsWith(PageKey.LIBRARY_PREFIX))
    }

    @Test
    fun `an unknown key has no fetch`() = runTest {
        assertNull(dao.fetch("a", PageKey.FAVORITES))
    }

    @Test
    fun `replaceEntries writes the ids in order and stamps the fetch`() = runTest {
        dao.replaceEntries("a", "k", listOf("x", "y", "z"), fetchedAt = 5, nextOffset = 3, endReached = false)

        assertEquals(listOf("x", "y", "z"), dao.entryIds("a", "k"))
        assertEquals(PageFetchEntity("a", "k", 5, 3, false), dao.fetch("a", "k"))
    }

    @Test
    fun `replaceEntries drops the old entries of the key only`() = runTest {
        dao.replaceEntries("a", "k", listOf("x", "y", "z"), 1, 3, false)
        dao.replaceEntries("a", "other", listOf("o"), 1, 1, true)

        dao.replaceEntries("a", "k", listOf("w"), 9, 1, true)

        assertEquals(listOf("w"), dao.entryIds("a", "k"))
        assertEquals(listOf("o"), dao.entryIds("a", "other"))
        assertEquals(PageFetchEntity("a", "k", 9, 1, true), dao.fetch("a", "k"))
    }

    @Test
    fun `appendEntries continues the key and keeps its fetch time`() = runTest {
        dao.replaceEntries("a", "k", listOf("x", "y"), fetchedAt = 5, nextOffset = 2, endReached = false)

        assertTrue(dao.appendEntries("a", "k", startPosition = 2, ids = listOf("z"), nextOffset = 3, endReached = true))

        assertEquals(listOf("x", "y", "z"), dao.entryIds("a", "k"))
        assertEquals(PageFetchEntity("a", "k", 5, 3, true), dao.fetch("a", "k"))
    }

    @Test
    fun `appendEntries from an earlier position replaces the tail without duplicates`() = runTest {
        dao.replaceEntries("a", "k", listOf("x", "y", "z"), 5, 3, false)

        dao.appendEntries("a", "k", startPosition = 2, ids = listOf("z2", "w"), nextOffset = 4, endReached = false)

        assertEquals(listOf("x", "y", "z2", "w"), dao.entryIds("a", "k"))
    }

    @Test
    fun `appendEntries without a first page writes nothing`() = runTest {
        assertFalse(dao.appendEntries("a", "k", 0, listOf("x"), 1, true))

        assertTrue(dao.entryIds("a", "k").isEmpty())
        assertNull(dao.fetch("a", "k"))
    }

    @Test
    fun `deleteKeysWithPrefix removes the matching keys of one server`() = runTest {
        dao.replaceEntries("a", PageKey.library("albums", "newest"), listOf("x"), 1, 1, true)
        dao.replaceEntries("a", PageKey.library("artists", "all"), listOf("y"), 1, 1, true)
        dao.replaceEntries("a", PageKey.FAVORITES, listOf("z"), 1, 1, true)
        dao.replaceEntries("a", "LIBRARY:upper", listOf("u"), 1, 1, true)
        dao.replaceEntries("b", PageKey.library("albums", "newest"), listOf("x"), 1, 1, true)

        dao.deleteKeysWithPrefix("a", PageKey.LIBRARY_PREFIX)

        assertNull(dao.fetch("a", PageKey.library("albums", "newest")))
        assertTrue(dao.entryIds("a", PageKey.library("artists", "all")).isEmpty())
        assertEquals(listOf("z"), dao.entryIds("a", PageKey.FAVORITES))
        assertEquals(listOf("u"), dao.entryIds("a", "LIBRARY:upper"))
        assertEquals(listOf("x"), dao.entryIds("b", PageKey.library("albums", "newest")))
    }

    @Test
    fun `a prefix with like wildcards is matched literally`() = runTest {
        dao.replaceEntries("a", "lib_x", listOf("x"), 1, 1, true)
        dao.replaceEntries("a", "lib%y", listOf("y"), 1, 1, true)

        dao.deleteKeysWithPrefix("a", "lib%")

        assertEquals(listOf("x"), dao.entryIds("a", "lib_x"))
        assertTrue(dao.entryIds("a", "lib%y").isEmpty())
    }

    @Test
    fun `observeFetch follows the writes`() = runTest {
        dao.observeFetch("a", "k").test {
            assertNull(awaitItem())
            dao.replaceEntries("a", "k", listOf("x"), 5, 1, false)
            assertEquals(PageFetchEntity("a", "k", 5, 1, false), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting the server removes its fetches and entries`() = runTest {
        dao.replaceEntries("a", "k", listOf("x"), 1, 1, true)
        dao.replaceEntries("b", "k", listOf("x"), 1, 1, true)

        database.serverDao().delete("a")

        assertNull(dao.fetch("a", "k"))
        assertTrue(dao.entryIds("a", "k").isEmpty())
        assertEquals(listOf("x"), dao.entryIds("b", "k"))
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-page-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderPageDao(holder)
        holderDao.replaceEntries("a", "k", listOf("x"), 5, 1, false)
        holderDao.appendEntries("a", "k", 1, listOf("y"), 2, true)
        assertEquals(listOf("x", "y"), holderDao.entryIds("a", "k"))
        assertEquals(PageFetchEntity("a", "k", 5, 2, true), holderDao.fetch("a", "k"))

        holderDao.observeFetch("a", "k").test {
            assertEquals(PageFetchEntity("a", "k", 5, 2, true), awaitItem())
            holder.closeAndDeleteFiles()
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        holder.database.serverDao().insert(server("a"))
        holderDao.replaceEntries("a", "k", listOf("x"), 5, 1, false)
        holderDao.deleteKeysWithPrefix("a", "k")
        assertNull(holderDao.fetch("a", "k"))
        holder.close()
        context.deleteDatabase(name)
    }
}
