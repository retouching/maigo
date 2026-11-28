package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.entity.ServerEntity

@RunWith(RobolectricTestRunner::class)
class MaigoDatabaseHolderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "holder-test.db"
    private val file: File get() = context.getDatabasePath(name)
    private var builds = 0
    private val holder = MaigoDatabaseHolder(file) {
        builds++
        Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
    }

    private val entity = ServerEntity("s1", "OPEN_SUBSONIC", "Home", "navidrome", "0.58.0", "1.16.1", true, 1L)

    @Before
    fun setUp() {
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        holder.close()
        context.deleteDatabase(name)
    }

    @Test
    fun `the database is built once and reused`() {
        assertSame(holder.database, holder.database)
        assertEquals(1, builds)
    }

    @Test
    fun `close drops the instance and the next access builds a new one`() {
        val first = holder.database
        holder.close()
        assertFalse(first.isOpen)
        assertNotSame(first, holder.database)
        assertEquals(2, builds)
    }

    @Test
    fun `close before any access does nothing`() {
        holder.close()
        assertEquals(0, builds)
    }

    @Test
    fun `closeAndDeleteFiles removes the database and its companions`() = runTest {
        holder.database.serverDao().insert(entity)
        val companions = listOf("-wal", "-shm", "-journal").map { File(file.path + it).apply { createNewFile() } }

        assertTrue(holder.closeAndDeleteFiles())

        assertFalse(file.exists())
        companions.forEach { assertFalse(it.name, it.exists()) }
        assertNull(holder.database.serverDao().observeFirst().first())
    }

    @Test
    fun `the holder dao follows the rebuilt database`() = runTest {
        val dao = HolderServerDao(holder)
        dao.insert(entity)
        assertEquals(entity, dao.observeFirst().first())

        holder.closeAndDeleteFiles()

        assertNull(dao.observeFirst().first())
    }

    @Test
    fun `a flow created before a reset reads the new database once collected`() = runTest {
        val dao = HolderServerDao(holder)
        dao.insert(entity)
        val flow = dao.observeFirst()

        holder.closeAndDeleteFiles()

        assertNull(flow.first())
    }

    @Test
    fun `a collector running during a reset receives the rebuilt database`() = runTest {
        val dao = HolderServerDao(holder)
        dao.insert(entity)
        dao.observeFirst().test {
            assertEquals(entity, awaitItem())
            holder.closeAndDeleteFiles()
            assertNull(awaitItem())
            dao.insert(entity)
            assertEquals(entity, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `close bumps the generation`() {
        val before = holder.generation.value
        holder.database
        holder.close()
        assertEquals(before + 1, holder.generation.value)
    }

    @Test
    fun `closeAndDeleteFiles reports a file it cannot delete`() {
        val journal = File(file.path + "-journal").apply { mkdirs() }
        File(journal, "child").writeBytes(byteArrayOf(1))
        try {
            assertFalse(holder.closeAndDeleteFiles())
        } finally {
            journal.deleteRecursively()
        }
    }
}
