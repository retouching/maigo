package party.maigo.music.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import app.cash.turbine.test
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
    fun `inserting an existing id fails`() = runTest {
        dao.insert(entity())
        try {
            dao.insert(entity())
            fail("Expected a constraint failure")
        } catch (_: SQLiteConstraintException) {
            // expected
        }
    }
}
