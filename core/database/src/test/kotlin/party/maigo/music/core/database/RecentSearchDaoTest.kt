package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.dao.HolderRecentSearchDao
import party.maigo.music.core.database.dao.RecentSearchDao
import party.maigo.music.core.database.entity.RecentSearchEntity

@RunWith(RobolectricTestRunner::class)
class RecentSearchDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: RecentSearchDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.recentSearchDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `searches are listed newest first`() = runTest {
        dao.record("a", "Lune", "lune", 1)
        dao.record("a", "Soleil", "soleil", 3)
        dao.record("a", "Étoile", "etoile", 2)

        assertEquals(listOf("Soleil", "Étoile", "Lune"), dao.observe("a").first().map { it.query })
    }

    @Test
    fun `the same normalized query is one line with the last text and time`() = runTest {
        dao.record("a", "Étoile", "etoile", 1)
        dao.record("a", "etoile", "etoile", 5)

        assertEquals(listOf(RecentSearchEntity("a", "etoile", "etoile", 5)), dao.observe("a").first())
    }

    @Test
    fun `only the ten latest searches are kept`() = runTest {
        repeat(12) { dao.record("a", "Query $it", "query $it", it.toLong()) }

        val kept = dao.observe("a", limit = 50).first()
        assertEquals(RecentSearchDao.MAX_RECENT, kept.size)
        assertEquals((11 downTo 2).map { "query $it" }, kept.map { it.queryNorm })
    }

    @Test
    fun `the limit of another server is counted apart`() = runTest {
        repeat(10) { dao.record("a", "A $it", "a $it", it.toLong()) }
        dao.record("b", "B", "b", 100)

        assertEquals(10, dao.observe("a").first().size)
        assertEquals(1, dao.observe("b").first().size)
    }

    @Test
    fun `observe applies the limit`() = runTest {
        repeat(5) { dao.record("a", "Q $it", "q $it", it.toLong()) }

        assertEquals(listOf("q 4", "q 3"), dao.observe("a", limit = 2).first().map { it.queryNorm })
    }

    @Test
    fun `delete and clear stay in their server`() = runTest {
        dao.record("a", "Lune", "lune", 1)
        dao.record("a", "Soleil", "soleil", 2)
        dao.record("b", "Lune", "lune", 1)

        dao.delete("a", "lune")
        assertEquals(listOf("soleil"), dao.observe("a").first().map { it.queryNorm })

        dao.clear("a")
        assertTrue(dao.observe("a").first().isEmpty())
        assertEquals(1, dao.observe("b").first().size)
    }

    @Test
    fun `deleting the server removes its searches`() = runTest {
        dao.record("a", "Lune", "lune", 1)
        dao.record("b", "Lune", "lune", 1)

        database.serverDao().delete("a")

        assertTrue(dao.observe("a").first().isEmpty())
        assertEquals(1, dao.observe("b").first().size)
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-recent-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderRecentSearchDao(holder)
        holderDao.record("a", "Lune", "lune", 1)
        holderDao.record("a", "Soleil", "soleil", 2)
        holderDao.delete("a", "soleil")

        holderDao.observe("a").test {
            assertEquals(listOf("lune"), awaitItem().map { it.queryNorm })
            holder.closeAndDeleteFiles()
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        holder.database.serverDao().insert(server("a"))
        holderDao.record("a", "Lune", "lune", 1)
        holderDao.clear("a")
        assertTrue(holderDao.observe("a").first().isEmpty())
        holder.close()
        context.deleteDatabase(name)
    }
}
