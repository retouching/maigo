package party.maigo.music.core.data.pins

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.dao.PinDao
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultPinsRepositoryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val clock = FakeClock(1_000L)
    private lateinit var database: MaigoDatabase
    private lateinit var repository: DefaultPinsRepository

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(server("s"))
        database.serverDao().insert(server("t"))
        repository = DefaultPinsRepository(database.pinDao(), clock, TestDispatcherProvider(dispatcher))
    }

    @After
    fun tearDown() = database.close()

    private fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    @Test
    fun `pins are listed latest first with the copy taken when pinning`() = runTest(dispatcher) {
        repository.toggle("s", PinKind.Album, "al1", "Paper Lanterns", "Zinc Owls", "c-al1")
        clock.advanceBy(10)
        repository.toggle("s", PinKind.Playlist, "pl1", "Night Drive", "Mika", null)
        clock.advanceBy(10)
        repository.toggle("s", PinKind.Artist, "ar1", "Zinc Owls", null, "c-ar1")

        assertEquals(
            listOf(
                Pin(PinKind.Artist, "ar1", "Zinc Owls", null, CoverArt("s", "c-ar1")),
                Pin(PinKind.Playlist, "pl1", "Night Drive", "Mika", null),
                Pin(PinKind.Album, "al1", "Paper Lanterns", "Zinc Owls", CoverArt("s", "c-al1"))
            ),
            repository.observePins("s").first()
        )
    }

    @Test
    fun `toggling twice unpins`() = runTest(dispatcher) {
        repository.observeIsPinned("s", PinKind.Album, "al1").test {
            assertFalse(awaitItem())
            assertEquals(AppResult.Success(Unit), repository.toggle("s", PinKind.Album, "al1", "A", null, null))
            assertTrue(awaitItem())
            assertEquals(AppResult.Success(Unit), repository.toggle("s", PinKind.Album, "al1", "A", null, null))
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(emptyList<Pin>(), repository.observePins("s").first())
    }

    @Test
    fun `the same id of another kind is another pin`() = runTest(dispatcher) {
        repository.toggle("s", PinKind.Album, "x1", "Album", null, null)
        repository.toggle("s", PinKind.Artist, "x1", "Artist", null, null)
        repository.toggle("s", PinKind.Album, "x1", "Album", null, null)

        assertEquals(listOf(PinKind.Artist), repository.observePins("s").first().map { it.kind })
    }

    @Test
    fun `pins are isolated by server`() = runTest(dispatcher) {
        repository.toggle("s", PinKind.Album, "al1", "Paper Lanterns", null, null)

        assertTrue(repository.observePins("t").first().isEmpty())
        assertFalse(repository.observeIsPinned("t", PinKind.Album, "al1").first())
        repository.toggle("t", PinKind.Album, "al1", "Paper Lanterns", null, null)
        repository.toggle("t", PinKind.Album, "al1", "Paper Lanterns", null, null)
        assertTrue(repository.observeIsPinned("s", PinKind.Album, "al1").first())
    }

    @Test
    fun `deleting the server removes its pins`() = runTest(dispatcher) {
        repository.toggle("s", PinKind.Album, "al1", "Paper Lanterns", null, null)
        repository.toggle("t", PinKind.Album, "al2", "Glass Rivers", null, null)

        database.serverDao().delete("s")

        assertTrue(repository.observePins("s").first().isEmpty())
        assertEquals(listOf("al2"), repository.observePins("t").first().map { it.id })
    }

    @Test
    fun `pins with the same time are ordered by kind then id`() = runTest(dispatcher) {
        repository.toggle("s", PinKind.Artist, "b", "B", null, null)
        repository.toggle("s", PinKind.Album, "z", "Z", null, null)
        repository.toggle("s", PinKind.Album, "a", "A", null, null)

        assertEquals(
            listOf(PinKind.Album to "a", PinKind.Album to "z", PinKind.Artist to "b"),
            repository.observePins("s").first().map { it.kind to it.id }
        )
    }

    @Test
    fun `two concurrent toggles of one item pin then unpin`() = runTest(dispatcher) {
        val racing = DefaultPinsRepository(SuspendingPinDao(), clock, TestDispatcherProvider(dispatcher))

        List(2) { async { racing.toggle("s", PinKind.Album, "al1", "A", null, null) } }.awaitAll()

        assertFalse(racing.observeIsPinned("s", PinKind.Album, "al1").first())
    }

    /** A DAO whose read suspends once before answering, so a second toggle can start between read and write. */
    private class SuspendingPinDao : PinDao {
        private val pinned = mutableSetOf<String>()

        override fun observePins(serverId: String): Flow<List<PinEntity>> = flow { emit(emptyList()) }

        override fun isPinned(serverId: String, kind: String, id: String): Flow<Boolean> = flow {
            val answer = id in pinned
            yield()
            emit(answer)
        }

        override suspend fun pin(entity: PinEntity) {
            pinned += entity.remoteId
        }

        override suspend fun unpin(serverId: String, kind: String, id: String) {
            pinned -= id
        }
    }
}
