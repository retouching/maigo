package party.maigo.music.core.data.storage

import androidx.room.Room
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.reset.CoverCacheCleaner
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PinKind
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.settings.StorageUsage
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultStorageRepositoryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val logger = RecordingLogger()
    private val events = mutableListOf<String>()
    private lateinit var database: MaigoDatabase

    private class FakeCovers(
        private val events: MutableList<String>,
        var size: Long = 0,
        val onClear: () -> Unit = {}
    ) : CoverCacheCleaner {
        override fun sizeBytes(): Long = size

        override fun clear() {
            events += "covers"
            onClear()
        }
    }

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        database.catalogDao().upsertAlbums(listOf(album("al1")))
    }

    @After
    fun tearDown() = database.close()

    private fun albumRows(): Int = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM albums")
        .use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun album(id: String) = AlbumEntity(
        serverId = "s", id = id, name = "Album $id", nameNorm = "album $id", sortName = null,
        displayArtist = "Artist", displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1,
        durationMs = 1000, playCount = 0, playedAt = null, createdAt = 1, starredAt = null, coverArtId = null,
        musicBrainzId = null, isCompilation = false, fetchedAt = 1
    )

    private fun repository(covers: CoverCacheCleaner = FakeCovers(events)) = DefaultStorageRepository(
        database.storageDao(),
        covers,
        TestDispatcherProvider(dispatcher),
        logger
    )

    @Test
    fun `usage adds the cover cache to the bytes the database uses`() = runTest(dispatcher) {
        val usage = (repository(FakeCovers(events, size = 1234)).usage() as AppResult.Success).value

        assertEquals(1234L, usage.coversBytes)
        assertEquals(database.storageDao().usedBytes(), usage.dataBytes)
        assertTrue(usage.dataBytes > 0)
        assertEquals(StorageUsage(1234, usage.dataBytes), usage)
    }

    @Test
    fun `clearing the cache empties the catalog then the covers, and keeps pins and pending favorites`() =
        runTest(dispatcher) {
            val pin = PinEntity("s", PinKind.ALBUM, "al1", "Name", null, null, 3)
            database.pinDao().pin(pin)
            database.outboxDao().starOptimistically("s", StarKind.ALBUM, "al1", true, 5)
            val covers = FakeCovers(events) { events += "after-db:${albumRows()}" }

            assertEquals(AppResult.Success(Unit), repository(covers).clearCache("s"))

            assertEquals(listOf("covers", "after-db:0"), events)
            assertEquals(listOf(pin), database.pinDao().observePins("s").first())
            assertEquals(1, database.outboxDao().pending("s").size)
        }

    @Test
    fun `a failing database leaves the covers alone and reports a storage error`() = runTest(dispatcher) {
        val failing = repository()
        database.close()

        val result = failing.clearCache("s")

        assertTrue(result is AppResult.Failure)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a failing cover cache reports a storage error and logs the type only`() = runTest(dispatcher) {
        val broken = object : CoverCacheCleaner {
            override fun sizeBytes(): Long = 0

            override fun clear() = throw IOException("disk gone at /cache/covers-path")
        }

        assertEquals(AppResult.Failure(DomainError.StorageError), repository(broken).clearCache("s"))

        assertTrue(logger.entries.isNotEmpty())
        assertTrue(logger.entries.all { it.throwable == null && !it.message.contains("covers-path") })
    }

    @Test
    fun `a caller cancelled meanwhile does not stop the clearing halfway`() = runTest(dispatcher) {
        val job: Job = launch(start = CoroutineStart.UNDISPATCHED) { repository().clearCache("s") }

        job.cancel()
        scheduler.advanceUntilIdle()

        assertEquals(0, database.catalogDao().getAlbums("s").size)
        assertEquals(listOf("covers"), events)
    }
}
