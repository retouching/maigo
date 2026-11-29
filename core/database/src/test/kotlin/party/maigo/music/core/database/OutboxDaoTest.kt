package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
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
        dao.enqueue("a", StarKind.ARTIST, "ar1", starred = true, currentStarredAt = null, now = 10)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 20)
        dao.enqueue("a", StarKind.ALBUM, "al1", starred = false, currentStarredAt = 5, now = 30)
        // A rewrite moves the line behind the others.
        dao.enqueue("a", StarKind.ARTIST, "ar1", starred = true, currentStarredAt = null, now = 40)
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
    private suspend fun albumStar(id: String) = database.catalogDao().getAlbums("a").single { it.id == id }.starredAt

    @Test
    fun `toggling flips the shown star and queues it, and a second toggle cancels it`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))

        assertTrue(dao.toggle("a", StarKind.TRACK, "t1", now = 10))
        assertEquals(10L, trackStar("t1"))
        assertEquals(listOf(OutboxEntity("a", StarKind.TRACK, "t1", true, null, 10)), dao.pending("a"))

        assertFalse(dao.toggle("a", StarKind.TRACK, "t1", now = 20))
        assertNull(trackStar("t1"))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `toggling a starred album unstars it and keeps its old star to restore`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))

        assertFalse(dao.toggle("a", StarKind.ALBUM, "al1", now = 10))

        assertNull(albumStar("al1"))
        assertEquals(listOf(OutboxEntity("a", StarKind.ALBUM, "al1", false, 5, 10)), dao.pending("a"))
    }

    @Test
    fun `toggling an item without a row follows its pending line`() = runTest {
        assertTrue(dao.toggle("a", StarKind.ARTIST, "ghost", now = 10))
        assertFalse(dao.toggle("a", StarKind.ARTIST, "ghost", now = 20))

        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `an acknowledged line that did not change is deleted`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()

        dao.acknowledge(sent, now = 30)

        assertTrue(dao.pending("a").isEmpty())
        assertEquals(10L, trackStar("t1"))
    }

    @Test
    fun `an acknowledged line rewritten during the call is kept`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)
        dao.toggle("a", StarKind.TRACK, "t1", now = 21)

        dao.acknowledge(sent, now = 30)

        assertEquals(listOf(OutboxEntity("a", StarKind.TRACK, "t1", true, 10, 21)), dao.pending("a"))
        assertEquals(21L, trackStar("t1"))
    }

    @Test
    fun `a star sent while it was cancelled is queued back as an unstar`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        // Cancelled during the call: the line goes, but the server now has the star.
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)

        dao.acknowledge(sent, now = 30)

        assertEquals(listOf(OutboxEntity("a", StarKind.TRACK, "t1", false, 10, 30)), dao.pending("a"))
        assertNull(trackStar("t1"))
    }

    @Test
    fun `an unstar sent while it was cancelled is queued back as a star with the old time`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))
        dao.toggle("a", StarKind.ALBUM, "al1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.ALBUM, "al1", now = 20)
        // A refresh read the server after the unstar reached it.
        dao.setStarred("a", StarKind.ALBUM, "al1", null)

        dao.acknowledge(sent, now = 30)

        assertEquals(listOf(OutboxEntity("a", StarKind.ALBUM, "al1", true, null, 30)), dao.pending("a"))
        assertEquals(5L, albumStar("al1"))
    }

    @Test
    fun `a line queued back moves past the time it was sent with`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)

        dao.acknowledge(sent, now = 5)

        assertEquals(11L, dao.pending("a").single().createdAt)
    }

    @Test
    fun `an unsure send queues a cancelled line back and keeps the others`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1"), track("a", "t2")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        dao.toggle("a", StarKind.TRACK, "t2", now = 11)
        val (sent1, sent2) = dao.pending("a")
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)

        dao.requeueIfDropped(sent1, now = 30)
        dao.requeueIfDropped(sent2, now = 30)

        assertEquals(
            listOf(
                OutboxEntity("a", StarKind.TRACK, "t2", true, null, 11),
                OutboxEntity("a", StarKind.TRACK, "t1", false, 10, 30)
            ),
            dao.pending("a")
        )
    }

    @Test
    fun `nothing is queued back once the server is gone`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        database.serverDao().delete("a")

        dao.acknowledge(sent, now = 30)
        dao.requeueIfDropped(sent, now = 30)

        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `a refused star is rolled back and its line deleted`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)

        assertTrue(dao.rollbackIfUnchanged(dao.pending("a").single()))

        assertNull(trackStar("t1"))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `a refused unstar gets its exact old star back`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))
        dao.toggle("a", StarKind.ALBUM, "al1", now = 10)

        assertTrue(dao.rollbackIfUnchanged(dao.pending("a").single()))

        assertEquals(5L, albumStar("al1"))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `a refusal does not undo a line rewritten during the call`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)
        dao.toggle("a", StarKind.TRACK, "t1", now = 21)

        assertFalse(dao.rollbackIfUnchanged(sent))

        assertEquals(21L, trackStar("t1"))
        assertEquals(1, dao.pending("a").size)
    }

    @Test
    fun `a refusal after a cancel during the call changes nothing`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)

        assertFalse(dao.rollbackIfUnchanged(sent))

        assertNull(trackStar("t1"))
        assertTrue(dao.pending("a").isEmpty())
    }

    @Test
    fun `the holder delegate reaches the new writes`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-outbox-writes-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        holder.database.catalogDao().upsertTracks(listOf(track("a", "t1"), track("a", "t2"), track("a", "t3")))
        val holderDao = HolderOutboxDao(holder)

        assertTrue(holderDao.toggle("a", StarKind.TRACK, "t1", now = 10))
        holderDao.toggle("a", StarKind.TRACK, "t2", now = 11)
        holderDao.toggle("a", StarKind.TRACK, "t3", now = 12)
        val (first, second, third) = holderDao.pending("a")
        holderDao.acknowledge(first, now = 20)
        holderDao.requeueIfDropped(second, now = 20)
        assertTrue(holderDao.rollbackIfUnchanged(third))

        assertEquals(listOf("t2"), holderDao.pending("a").map { it.remoteId })
        holder.close()
        context.deleteDatabase(name)
    }

    @Test
    fun `line reads one pending line, null without one`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 10)

        assertEquals(OutboxEntity("a", StarKind.TRACK, "t1", true, null, 10), dao.line("a", StarKind.TRACK, "t1"))
        assertNull(dao.line("a", StarKind.ALBUM, "t1"))
        assertNull(dao.line("b", StarKind.TRACK, "t1"))
    }

    @Test
    fun `a line rewritten during a successful star gets that star as the state to restore`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.TRACK, "t1", now = 20)
        dao.toggle("a", StarKind.TRACK, "t1", now = 21)

        dao.acknowledge(sent, now = 30)

        val kept = dao.pending("a").single()
        assertEquals(OutboxEntity("a", StarKind.TRACK, "t1", true, 10, 21), kept)
        // The resend is refused: the server still has the star that was sent, so the heart stays.
        assertTrue(dao.rollbackIfUnchanged(kept))
        assertEquals(10L, trackStar("t1"))
    }

    @Test
    fun `a line rewritten during a successful unstar gets no star to restore`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))
        dao.toggle("a", StarKind.ALBUM, "al1", now = 10)
        val sent = dao.pending("a").single()
        dao.toggle("a", StarKind.ALBUM, "al1", now = 20)
        dao.toggle("a", StarKind.ALBUM, "al1", now = 21)

        dao.acknowledge(sent, now = 30)

        val kept = dao.pending("a").single()
        assertEquals(OutboxEntity("a", StarKind.ALBUM, "al1", false, null, 21), kept)
        assertTrue(dao.rollbackIfUnchanged(kept))
        assertNull(albumStar("al1"))
    }

    @Test
    fun `a new line after a cancel never reuses the time of the line before`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        dao.toggle("a", StarKind.TRACK, "t1", now = 10)

        dao.toggle("a", StarKind.TRACK, "t1", now = 10)
        assertEquals(11L, dao.pending("a").single().createdAt)

        dao.toggle("a", StarKind.TRACK, "t1", now = 3)
        dao.toggle("a", StarKind.TRACK, "t1", now = 3)
        assertEquals(12L, dao.pending("a").single().createdAt)
    }

    @Test
    fun `a new line after a delete stays past the old one when the clock goes back`() = runTest {
        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 100)
        dao.enqueue("a", StarKind.TRACK, "t1", starred = false, currentStarredAt = 100, now = 100)
        assertTrue(dao.pending("a").isEmpty())

        dao.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 50)

        assertEquals(101L, dao.pending("a").single().createdAt)
    }

    @Test
    fun `concurrent writes on one server never share a created_at`() = runTest {
        val writes = (1..50).map { i ->
            async(Dispatchers.Default) {
                dao.enqueue("a", StarKind.TRACK, "t$i", starred = true, currentStarredAt = null, now = 10)
            }
        }
        writes.awaitAll()

        val times = dao.pending("a").map { it.createdAt }
        assertEquals(50, times.toSet().size)
    }
}
