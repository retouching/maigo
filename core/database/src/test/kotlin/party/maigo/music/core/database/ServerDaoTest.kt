package party.maigo.music.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ServerEntity

@RunWith(RobolectricTestRunner::class)
class ServerDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: ServerDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.serverDao()
    }

    @After
    fun tearDown() = database.close()

    private fun entity(id: String = "s1", createdAt: Long = 1L) = ServerEntity(
        id = id,
        type = "OPEN_SUBSONIC",
        name = "Home",
        serverType = "navidrome",
        serverVersion = "0.55.0",
        apiVersion = "1.16.1",
        openSubsonic = true,
        createdAt = createdAt
    )

    @Test
    fun `observeFirst emits null then the inserted entity`() = runTest {
        dao.observeFirst().test {
            assertNull(awaitItem())
            dao.insert(entity())
            assertEquals(entity(), awaitItem())
        }
    }

    @Test
    fun `observeFirst returns the oldest server`() = runTest {
        dao.insert(entity("late", createdAt = 9L))
        dao.insert(entity("early", createdAt = 2L))
        dao.observeFirst().test {
            assertEquals("early", awaitItem()?.id)
        }
    }

    @Test
    fun `firstId reads the id of the oldest server, null without one`() = runTest {
        assertNull(dao.firstId())
        dao.insert(entity("late", createdAt = 9L))
        dao.insert(entity("early", createdAt = 2L))

        assertEquals("early", dao.firstId())
    }

    @Test
    fun `inserting an existing id fails`() = runTest {
        dao.insert(entity())
        try {
            dao.insert(entity())
            fail("Expected a constraint failure")
        } catch (_: SQLiteConstraintException) {
            // expected
        }
    }

    @Test
    fun `delete removes the server and cascades to its cache, leaving the other servers`() = runTest {
        dao.insert(entity("a", createdAt = 1L))
        dao.insert(entity("b", createdAt = 2L))
        database.catalogDao().upsertAlbums(listOf(album("a"), album("b")))

        dao.delete("a")

        assertEquals("b", dao.observeFirst().first()?.id)
        val left = database.query("SELECT server_id FROM albums", emptyArray()).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        assertEquals(listOf("b"), left)
    }

    @Test
    fun `exists is true only for a stored id`() = runTest {
        dao.insert(entity("a"))
        assertEquals(true, dao.exists("a"))
        assertEquals(false, dao.exists("b"))
        dao.delete("a")
        assertEquals(false, dao.exists("a"))
    }

    @Test
    fun `delete of an unknown id changes nothing`() = runTest {
        dao.insert(entity())
        dao.delete("missing")
        assertEquals("s1", dao.observeFirst().first()?.id)
    }

    private fun album(server: String) = AlbumEntity(
        serverId = server, id = "al", name = "Album", nameNorm = "album", sortName = null, displayArtist = "Artist",
        displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1, durationMs = 1000, playCount = 0,
        playedAt = null, createdAt = 1, starredAt = null, coverArtId = null, musicBrainzId = null,
        isCompilation = false, fetchedAt = 1
    )
}
