package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.TestRows.album
import party.maigo.music.core.database.TestRows.artist
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.TestRows.track
import party.maigo.music.core.database.dao.HolderOutboxDao
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.entity.StarKind

@RunWith(RobolectricTestRunner::class)
class OutboxDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: OutboxDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.outboxDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private suspend fun trackStar(id: String) = database.catalogDao().getTracks("a").single { it.id == id }.starredAt

    @Test
    fun `a first action keeps the state from before it`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)

        assertEquals(listOf(OutboxEntity("a", StarKind.TRACK, "t1", true, null, 10)), dao.pending("a"))
    }

    @Test
    fun `starring then unstarring offline removes the line`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = false, currentStarredAt = 10, now = 20)

        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `unstarring then starring again offline removes the line`() = runTest {
        dao.enqueue("a", StarKind.ALBUM, "al1", starred = false, currentStarredAt = 100, now = 10)
        dao.enqueue("a", StarKind.ALBUM, "al1", starred = true, currentStarredAt = null, now = 20)

        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `the last wanted state wins and keeps the first previous state`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = false, currentStarredAt = 10, now = 20)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 30)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = 30, now = 40)

        assertEquals(listOf(OutboxEntity("a", StarKind.TRACK, "t1", true, null, 40)), dao.pending("a"))
    }

    @Test
    fun `a rewrite in the same millisecond still changes created_at`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = 10, now = 10)

        assertEquals(0, dao.deleteIfUnchanged("a", StarKind.TRACK, "t1", createdAt = 10))
        assertEquals(11L, dao.pending("a").single().createdAt)
    }

    @Test
    fun `deleteIfUnchanged removes the line it sent`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)

        assertEquals(1, dao.deleteIfUnchanged("a", StarKind.TRACK, "t1", createdAt = 10))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `deleteIfUnchanged keeps a line rewritten during the call`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        val sent = dao.pending("a").single()
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = 10, now = 25)

        assertEquals(0, dao.deleteIfUnchanged("a", StarKind.TRACK, "t1", sent.createdAt))
        assertEquals(25L, dao.pending("a").single().createdAt)
    }

    @Test
    fun `pending lists one server in created_at order`() = runTest {
        dao.enqueue("a", StarKind.ARTIST, "ar1", starred = true, currentStarredAt = null, now = 30)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("a", StarKind.ALBUM, "al1", starred = false, currentStarredAt = 5, now = 20)
        dao.enqueue("b", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 1)

        assertEquals(listOf("t1", "al1", "ar1"), dao.pending("a").map { it.remoteId })
    }

    @Test
    fun `pending ids and the count follow the queue`() = runTest {
        dao.observePendingIds("a").test {
            assertEquals(emptySet<OutboxKey>(), awaitItem())
            dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
            assertEquals(setOf(OutboxKey(StarKind.TRACK, "t1")), awaitItem())
            dao.enqueue("a", StarKind.ALBUM, "t1", starred = true, currentStarredAt = null, now = 11)
            assertEquals(setOf(OutboxKey(StarKind.TRACK, "t1"), OutboxKey(StarKind.ALBUM, "t1")), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        dao.count("a").test {
            assertEquals(2, awaitItem())
            dao.deleteIfUnchanged("a", StarKind.TRACK, "t1", 10)
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, dao.count("b").first())
    }

    @Test
    fun `starOptimistically writes the row and the queue together`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))
        database.catalogDao().upsertArtists(listOf(artist("a", "ar1")))

        dao.starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 10)
        dao.starOptimistically("a", StarKind.ALBUM, "al1", starred = false, now = 11)
        dao.starOptimistically("a", StarKind.ARTIST, "ar1", starred = true, now = 12)

        assertEquals(10L, trackStar("t1"))
        assertNull(database.catalogDao().getAlbums("a").single().starredAt)
        assertEquals(12L, database.catalogDao().getArtists("a").single().starredAt)
        assertEquals(
            listOf(
                OutboxEntity("a", StarKind.TRACK, "t1", true, null, 10),
                OutboxEntity("a", StarKind.ALBUM, "al1", false, 5, 11),
                OutboxEntity("a", StarKind.ARTIST, "ar1", true, null, 12)
            ),
            dao.pending("a")
        )
    }

    @Test
    fun `an optimistic round trip restores the exact star from before`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = 5)))

        dao.starOptimistically("a", StarKind.TRACK, "t1", starred = false, now = 10)
        assertNull(trackStar("t1"))
        dao.starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 20)

        assertEquals(5L, trackStar("t1"))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `setStarred changes only the given server row`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1"), track("a", "t2")))
        database.catalogDao().upsertTracks(listOf(track("b", "t1")))

        dao.setStarred("a", StarKind.TRACK, "t1", 7)

        assertEquals(7L, trackStar("t1"))
        assertNull(trackStar("t2"))
        assertNull(database.catalogDao().getTracks("b").single().starredAt)
    }

    @Test
    fun `an unknown kind is refused`() = runTest {
        val failure = runCatching { dao.setStarred("a", "playlist", "p1", 7) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun `deleting the server removes its queue`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("b", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)

        database.serverDao().delete("a")

        assertTrue(dao.pending("a").isEmpty())
        assertEquals(1, dao.pending("b").size)
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-outbox-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        holder.database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        val holderDao = HolderOutboxDao(holder)
        holderDao.starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 10)
        holderDao.enqueue("a", StarKind.ALBUM, "al1", starred = true, currentStarredAt = null, now = 11)
        holderDao.setStarred("a", StarKind.TRACK, "t1", 12)
        assertEquals(2, holderDao.pending("a").size)
        assertEquals(1, holderDao.deleteIfUnchanged("a", StarKind.ALBUM, "al1", 11))

        holderDao.count("a").test {
            assertEquals(1, awaitItem())
            holder.closeAndDeleteFiles()
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        holderDao.observePendingIds("a").test {
            assertEquals(emptySet<OutboxKey>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
        context.deleteDatabase(name)
    }
}
