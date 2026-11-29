package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.dao.HolderPinDao
import party.maigo.music.core.database.dao.PinDao
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PinKind

@RunWith(RobolectricTestRunner::class)
class PinDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: PinDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.pinDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun pin(server: String, kind: String, id: String, at: Long) =
        PinEntity(server, kind, id, "Name $id", "Sub $id", "cover-$id", at)

    @Test
    fun `pins are listed newest first, by server`() = runTest {
        dao.pin(pin("a", PinKind.ALBUM, "al1", 1))
        dao.pin(pin("a", PinKind.ARTIST, "ar1", 3))
        dao.pin(pin("a", PinKind.PLAYLIST, "p1", 2))
        dao.pin(pin("b", PinKind.ALBUM, "al9", 9))

        assertEquals(
            listOf(
                pin("a", PinKind.ARTIST, "ar1", 3),
                pin("a", PinKind.PLAYLIST, "p1", 2),
                pin("a", PinKind.ALBUM, "al1", 1)
            ),
            dao.observePins("a").first()
        )
    }

    @Test
    fun `pinning again replaces the copy and the pin time`() = runTest {
        dao.pin(pin("a", PinKind.ALBUM, "al1", 1))
        dao.pin(pin("a", PinKind.ALBUM, "al1", 5).copy(name = "Renamed"))

        assertEquals(listOf(pin("a", PinKind.ALBUM, "al1", 5).copy(name = "Renamed")), dao.observePins("a").first())
    }

    @Test
    fun `the same id of another kind is another pin`() = runTest {
        dao.pin(pin("a", PinKind.ALBUM, "x", 1))
        dao.pin(pin("a", PinKind.ARTIST, "x", 2))

        assertEquals(2, dao.observePins("a").first().size)
    }

    @Test
    fun `isPinned follows pin and unpin`() = runTest {
        dao.isPinned("a", PinKind.ALBUM, "al1").test {
            assertFalse(awaitItem())
            dao.pin(pin("a", PinKind.ALBUM, "al1", 1))
            assertTrue(awaitItem())
            dao.unpin("a", PinKind.ALBUM, "al1")
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unpin leaves the other server alone`() = runTest {
        dao.pin(pin("a", PinKind.ALBUM, "al1", 1))
        dao.pin(pin("b", PinKind.ALBUM, "al1", 1))

        dao.unpin("a", PinKind.ALBUM, "al1")

        assertTrue(dao.observePins("a").first().isEmpty())
        assertEquals(1, dao.observePins("b").first().size)
    }

    @Test
    fun `pins survive the deletion of the catalog rows they copy`() = runTest {
        database.catalogDao().upsertAlbums(listOf(TestRows.album("a", "al1")))
        dao.pin(pin("a", PinKind.ALBUM, "al1", 1))

        database.openHelper.writableDatabase.execSQL("DELETE FROM albums")

        assertEquals("Name al1", dao.observePins("a").first().single().name)
    }

    @Test
    fun `deleting the server removes its pins`() = runTest {
        dao.pin(pin("a", PinKind.ALBUM, "al1", 1))
        dao.pin(pin("b", PinKind.ALBUM, "al1", 1))

        database.serverDao().delete("a")

        assertTrue(dao.observePins("a").first().isEmpty())
        assertEquals(1, dao.observePins("b").first().size)
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-pin-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderPinDao(holder)
        holderDao.pin(pin("a", PinKind.ALBUM, "al1", 1))

        holderDao.observePins("a").test {
            assertEquals(1, awaitItem().size)
            holder.closeAndDeleteFiles()
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        holderDao.isPinned("a", PinKind.ALBUM, "al1").test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        holder.database.serverDao().insert(server("a"))
        holderDao.pin(pin("a", PinKind.ALBUM, "al1", 1))
        holderDao.unpin("a", PinKind.ALBUM, "al1")
        assertTrue(holderDao.observePins("a").first().isEmpty())
        holder.close()
        context.deleteDatabase(name)
    }
}
