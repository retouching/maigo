package party.maigo.music.core.data.favorites

import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.fakes.SettleRecordingOutboxDao
import party.maigo.music.core.data.home.DefaultHomeRepository
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.StarKind as RemoteStarKind
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OutboxFlusherTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val dispatchers = TestDispatcherProvider(dispatcher)
    private val provider = FakeMusicProvider()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val servers = FakeSessionServerRepository()
    private val logger = RecordingLogger()
    private val session = SessionEvents(servers, logger)
    private val clock = FakeClock(1_000L)
    private lateinit var database: MaigoDatabase
    private lateinit var outbox: OutboxDao

    @Before
    fun setUp() = runTest(dispatcher) {
        // Room runs on the test dispatcher, so the order of the calls and the writes follows virtual time.
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        outbox = database.outboxDao()
        database.serverDao().insert(server("s", createdAt = 1L))
        database.serverDao().insert(server("other", createdAt = 2L))
        database.catalogDao().upsertTracks(listOf(track("t1"), track("t2"), track("t3")))
        database.catalogDao().upsertAlbums(listOf(album("al1", starred = 500L)))
        database.catalogDao().upsertArtists(listOf(artist("ar1")))
    }

    @After
    fun tearDown() = database.close()

    private fun server(id: String, createdAt: Long) =
        ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, createdAt)

    private fun track(id: String, serverId: String = "s", starred: Long? = null) = TrackEntity(
        serverId = serverId, id = id, albumId = null, title = "Song $id", titleNorm = "song $id", sortTitle = null,
        displayArtist = "Band", displayArtistNorm = "band", trackNumber = null, discNumber = null, year = null,
        genre = null, durationMs = 1_000, bitRate = null, suffix = null, contentType = null, sizeBytes = null,
        playCount = 0, playedAt = null, starredAt = starred, coverArtId = null, replayGainTrackDb = null,
        replayGainAlbumDb = null, replayGainTrackPeak = null, replayGainAlbumPeak = null, musicBrainzId = null,
        createdAt = null, fetchedAt = 1
    )

    private fun album(id: String, starred: Long? = null) = AlbumEntity(
        serverId = "s", id = id, name = "Album $id", nameNorm = "album $id", sortName = null, displayArtist = "Band",
        displayArtistNorm = "band", year = null, genre = null, songCount = 1, durationMs = 1_000, playCount = 0,
        playedAt = null, createdAt = null, starredAt = starred, coverArtId = null, musicBrainzId = null,
        isCompilation = false, fetchedAt = 1
    )

    private fun artist(id: String) = ArtistEntity(
        serverId = "s", id = id, name = "Artist $id", nameNorm = "artist $id", sortName = null, albumCount = 1,
        starredAt = null, coverArtId = null, musicBrainzId = null, roles = "", fetchedAt = 1
    )

    /**
     * The application scope of a test: on the test dispatcher but not a child of the test, so `advanceUntilIdle`
     * runs its work (it skips `backgroundScope`) and the test does not wait for its endless collectors.
     */
    private lateinit var appScope: CoroutineScope

    private fun flusherTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        appScope = CoroutineScope(dispatcher + SupervisorJob())
        try {
            body()
        } finally {
            appScope.cancel()
        }
    }

    private fun flusher(dao: OutboxDao = outbox) = OutboxFlusher(
        appScope,
        dao,
        database.serverDao(),
        servers,
        provider,
        connectivity,
        reachability,
        session,
        clock,
        dispatchers,
        logger
    )

    /** Flips the item on server [serverId] now, then moves the clock on, as a tap would. */
    private suspend fun toggle(kind: String, id: String, serverId: String = "s"): Boolean =
        outbox.toggle(serverId, kind, id, clock.nowEpochMillis()).also { clock.advanceBy(10) }

    private suspend fun trackStar(id: String) = database.catalogDao().getTracks("s").single { it.id == id }.starredAt

    private suspend fun albumStar(id: String) = database.catalogDao().getAlbums("s").single { it.id == id }.starredAt

    private fun calls() = provider.callLog.filter { it.first() == "star" || it.first() == "unstar" }

    private fun star(kind: RemoteStarKind, id: String) = listOf("star", kind, id)

    private fun unstar(kind: RemoteStarKind, id: String) = listOf("unstar", kind, id)

    @Test
    fun `lines are sent in the order they were last written`() = flusherTest {
        toggle(StarKind.TRACK, "t2")
        toggle(StarKind.ALBUM, "al1")
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.ARTIST, "ar1")

        flusher().flush()

        assertEquals(
            listOf(
                star(RemoteStarKind.Song, "t2"),
                unstar(RemoteStarKind.Album, "al1"),
                star(RemoteStarKind.Song, "t1"),
                star(RemoteStarKind.Artist, "ar1")
            ),
            calls()
        )
        assertTrue(outbox.pending("s").isEmpty())
        assertEquals(1_000L, trackStar("t2"))
        assertNull(albumStar("al1"))
    }

    @Test
    fun `a rewrite moves a line behind the others`() = flusherTest {
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t1")

        flusher().flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t2"), star(RemoteStarKind.Song, "t1")), calls())
    }

    @Test
    fun `the last wanted state wins with a single call`() = flusherTest {
        toggle(StarKind.ALBUM, "al1")
        toggle(StarKind.ALBUM, "al1")
        toggle(StarKind.ALBUM, "al1")

        flusher().flush()

        assertEquals(listOf(unstar(RemoteStarKind.Album, "al1")), calls())
        assertNull(albumStar("al1"))
    }

    @Test
    fun `a star then an unstar offline sends nothing`() = flusherTest {
        connectivity.setOnline(false)
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t1")
        connectivity.setOnline(true)

        flusher().flush()

        assertTrue(calls().isEmpty())
        assertTrue(outbox.pending("s").isEmpty())
        assertNull(trackStar("t1"))
    }

    @Test
    fun `nothing is sent offline and the line stays`() = flusherTest {
        connectivity.setOnline(false)
        toggle(StarKind.TRACK, "t1")

        flusher().flush()

        assertTrue(calls().isEmpty())
        assertEquals(1, outbox.pending("s").size)
        assertEquals(1_000L, trackStar("t1"))
    }

    @Test
    fun `a line rewritten during the call is kept and sent again`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        val flusher = flusher()
        val sending = launch { flusher.flush() }
        advanceTimeBy(500)
        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())

        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t1")
        sending.join()

        val kept = outbox.pending("s").single()
        assertTrue(kept.starred)
        assertEquals(1_020L, kept.createdAt)
        assertEquals(1_020L, trackStar("t1"))

        flusher.flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "t1")), calls())
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `a star cancelled during its call is undone on the server`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        val flusher = flusher()
        val sending = launch { flusher.flush() }
        advanceTimeBy(500)

        toggle(StarKind.TRACK, "t1")
        sending.join()
        assertNull(trackStar("t1"))
        assertFalse(outbox.pending("s").single().starred)

        flusher.flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), unstar(RemoteStarKind.Song, "t1")), calls())
        assertTrue(outbox.pending("s").isEmpty())
        assertNull(trackStar("t1"))
    }

    @Test
    fun `a refused star is rolled back and the next line is still sent`() = flusherTest {
        provider.starResultsById["t1"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Forbidden))
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")

        flusher().flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "t2")), calls())
        assertNull(trackStar("t1"))
        assertEquals(1_010L, trackStar("t2"))
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `an unstar refused as not found gets its exact old star back`() = flusherTest {
        provider.unstarResult.fail(DomainError.NotFound)
        toggle(StarKind.ALBUM, "al1")
        assertNull(albumStar("al1"))

        flusher().flush()

        assertEquals(500L, albumStar("al1"))
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `a server error rolls back too and does not mark the server unreachable`() = flusherTest {
        provider.starResult.fail(DomainError.ServerError(0))
        toggle(StarKind.ARTIST, "ar1")

        flusher().flush()

        assertNull(database.catalogDao().getArtists("s").single().starredAt)
        assertTrue(outbox.pending("s").isEmpty())
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a refusal does not undo a line rewritten during the call`() = flusherTest {
        provider.starResult.fail(DomainError.NotFound)
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        val sending = launch { flusher().flush() }
        advanceTimeBy(500)

        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t1")
        sending.join()

        assertEquals(1_020L, trackStar("t1"))
        assertEquals(1, outbox.pending("s").size)
    }

    @Test
    fun `a network failure stops the loop, keeps the lines and marks the server unreachable`() = flusherTest {
        provider.starResult.fail(DomainError.Unreachable)
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")

        flusher().flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertEquals(listOf("t1", "t2"), outbox.pending("s").map { it.remoteId })
        assertEquals(1_000L, trackStar("t1"))
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a star cancelled during a timed out call is queued back as an unstar`() = flusherTest {
        provider.starResult.fail(DomainError.Timeout)
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        val sending = launch { flusher().flush() }
        advanceTimeBy(500)

        toggle(StarKind.TRACK, "t1")
        sending.join()

        assertFalse(outbox.pending("s").single().starred)
    }

    @Test
    fun `the lines go once the network comes back`() = flusherTest {
        val flusher = flusher()
        flusher.start()
        connectivity.setOnline(false)
        runCurrent()
        toggle(StarKind.TRACK, "t1")
        flusher.requestFlush()
        advanceUntilIdle()
        assertTrue(calls().isEmpty())

        connectivity.setOnline(true)
        advanceUntilIdle()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `a network cut during the loop keeps the rest until the network is back`() = flusherTest {
        val flusher = flusher()
        flusher.start()
        advanceUntilIdle()
        provider.starResult.fail(DomainError.NetworkUnavailable)
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        connectivity.setOnline(false)
        flusher.requestFlush()
        advanceUntilIdle()
        assertTrue(calls().isEmpty())

        connectivity.setOnline(true)
        advanceUntilIdle()
        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertEquals(2, outbox.pending("s").size)

        provider.starResult.succeed(Unit)
        connectivity.setOnline(false)
        runCurrent()
        connectivity.setOnline(true)
        advanceUntilIdle()

        assertEquals(3, calls().size)
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `the lines go once the server answers again`() = flusherTest {
        val flusher = flusher()
        flusher.start()
        advanceUntilIdle()
        provider.starResult.fail(DomainError.Timeout)
        toggle(StarKind.TRACK, "t1")
        flusher.requestFlush()
        advanceUntilIdle()
        assertTrue(reachability.unreachable.value)
        assertEquals(1, outbox.pending("s").size)

        provider.starResult.succeed(Unit)
        // Another page reached the server.
        reachability.reportSuccess()
        advanceUntilIdle()

        assertEquals(2, calls().size)
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `a success clears the unreachable server`() = flusherTest {
        reachability.reportFailure(DomainError.Unreachable)
        toggle(StarKind.TRACK, "t1")

        flusher().flush()

        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `rejected credentials sign out once and stop the loop`() = flusherTest {
        provider.starResult.fail(DomainError.Unauthorized)
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val flusher = flusher()

        flusher.flush()
        flusher.flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertEquals(listOf("s"), servers.signOutCalls)
        assertTrue(session.events.first() is SessionEvent.CredentialsRejected)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `one loop runs at a time`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val flusher = flusher()

        val first = launch { flusher.flush() }
        val second = launch { flusher.flush() }
        advanceTimeBy(500)
        assertEquals(1, calls().size)
        first.join()
        second.join()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "t2")), calls())
    }

    @Test
    fun `requests during a loop run one more loop`() = flusherTest {
        provider.starResult.delayMs = 1_000
        val flusher = flusher()
        toggle(StarKind.TRACK, "t1")
        flusher.requestFlush()
        advanceTimeBy(500)
        toggle(StarKind.TRACK, "t2")
        flusher.requestFlush()
        toggle(StarKind.TRACK, "t3")
        flusher.requestFlush()

        advanceUntilIdle()

        assertEquals(
            listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "t2"), star(RemoteStarKind.Song, "t3")),
            calls()
        )
        assertTrue(outbox.pending("s").isEmpty())
    }

    @Test
    fun `only the lines of the current server are sent`() = flusherTest {
        database.catalogDao().upsertTracks(listOf(track("x", serverId = "other")))
        toggle(StarKind.TRACK, "x", serverId = "other")
        toggle(StarKind.TRACK, "t1")

        flusher().flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertEquals(1, outbox.pending("other").size)
    }

    @Test
    fun `nothing is sent without saved credentials`() = flusherTest {
        servers.credentialsResult = AppResult.Failure(DomainError.StorageError)
        toggle(StarKind.TRACK, "t1")

        flusher().flush()

        assertTrue(calls().isEmpty())
        assertEquals(1, outbox.pending("s").size)
    }

    @Test
    fun `a home refresh while a change waits does not bring the old state back`() = flusherTest {
        val refresher = PageRefresher(
            servers,
            database.pageDao(),
            connectivity,
            reachability,
            session,
            clock,
            dispatchers,
            logger
        )
        val home = DefaultHomeRepository(database.homeDao(), provider, refresher, flusher(), clock, dispatchers)
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(emptyList())
        provider.genresResult.succeed(emptyList())
        provider.searchPageAnswer = { _, _, _ -> AppResult.Success(CatalogPage()) }
        provider.playlistsResult = AppResult.Success(emptyList())
        // The server still has al1 starred and t1 not.
        provider.starredResult = AppResult.Success(
            Starred2Dto(
                album = listOf(AlbumDto(id = "al1", name = "Album al1", starred = "2025-01-01T00:00:00Z")),
                song = listOf(SongDto(id = "t2", title = "Song t2", starred = "2025-01-01T00:00:00Z"))
            )
        )
        connectivity.setOnline(false)
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.ALBUM, "al1")
        connectivity.setOnline(true)

        assertEquals(AppResult.Success(Unit), home.refresh("s", force = true))

        assertEquals(1_000L, trackStar("t1"))
        assertNull(albumStar("al1"))
        assertTrue(trackStar("t2") != null)

        flusher().flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), unstar(RemoteStarKind.Album, "al1")), calls())
        assertEquals(1_000L, trackStar("t1"))
        assertNull(albumStar("al1"))
    }

    @Test
    fun `logs hold counts and error types, never ids`() = flusherTest {
        provider.starResultsById["t2"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Unreachable))
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")

        flusher().flush()

        val messages = logger.entries.map { it.message }
        assertTrue(messages.isNotEmpty())
        assertTrue(messages.any { "1" in it })
        assertTrue(messages.any { "Unreachable" in it })
        assertTrue(messages.none { "t1" in it || "t2" in it || "Song" in it || "music.example.org" in it })
    }

    @Test
    fun `start sends what an earlier run left`() = flusherTest {
        toggle(StarKind.TRACK, "t1")

        flusher().start()
        advanceUntilIdle()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
    }

    @Test
    fun `a line cancelled during an earlier call of the loop is not sent`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val sending = launch { flusher().flush() }
        advanceTimeBy(500)

        toggle(StarKind.TRACK, "t2")
        sending.join()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertTrue(outbox.pending("s").isEmpty())
        assertNull(trackStar("t2"))
    }

    @Test
    fun `a line rewritten during an earlier call waits for the next loop`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val flusher = flusher()
        val sending = launch { flusher.flush() }
        advanceTimeBy(500)

        toggle(StarKind.TRACK, "t2")
        toggle(StarKind.TRACK, "t2")
        sending.join()
        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())

        flusher.flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "t2")), calls())
    }

    @Test
    fun `nothing more is sent once the server is removed during a call`() = flusherTest {
        provider.starResult.delayMs = 1_000
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val sending = launch { flusher().flush() }
        advanceTimeBy(500)

        database.serverDao().delete("s")
        sending.join()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
    }

    @Test
    fun `a line of an unknown kind is dropped and the queue goes on`() = flusherTest {
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO outbox (server_id, kind, remote_id, starred, previous_starred_at, created_at) " +
                "VALUES ('s', 'playlist', 'p1', 1, NULL, 1)"
        )
        toggle(StarKind.TRACK, "t1")
        val flusher = flusher()

        flusher.flush()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1")), calls())
        assertTrue(outbox.pending("s").isEmpty())
        assertTrue(logger.entries.none { "p1" in it.message || "playlist" in it.message })
        assertTrue(logger.entries.any { "unknown kind" in it.message })
    }

    @Test
    fun `every line the flusher settles moves its counter`() = flusherTest {
        provider.starResultsById["t2"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.NotFound))
        provider.starResultsById["t3"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Timeout))
        val flusher = flusher()
        val start = flusher.settled()
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        toggle(StarKind.TRACK, "t3")

        flusher.flush()

        // Sent, refused, then an answer that never came (the line is kept and checked for a requeue).
        assertEquals(start + 3, flusher.settled())
        assertEquals(listOf("t3"), outbox.pending("s").map { it.remoteId })
    }

    @Test
    fun `the counter moves before each settling write, so no refresh can stamp in between`() = flusherTest {
        provider.starResultsById["t2"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Forbidden))
        provider.starResultsById["t3"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Unreachable))
        val recording = SettleRecordingOutboxDao(outbox)
        val flusher = flusher(recording)
        recording.readCounter = flusher::settled
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        toggle(StarKind.TRACK, "t3")

        flusher.flush()

        assertEquals(
            listOf("acknowledge" to 1L, "rollbackIfUnchanged" to 2L, "requeueIfDropped" to 3L),
            recording.settleCalls
        )
    }

    @Test
    fun `a loop stopped by a removed server asks for another one for the next server`() = flusherTest {
        provider.starResult.delayMs = 1_000
        database.catalogDao().upsertTracks(listOf(track("x", serverId = "other")))
        toggle(StarKind.TRACK, "x", serverId = "other")
        toggle(StarKind.TRACK, "t1")
        toggle(StarKind.TRACK, "t2")
        val flusher = flusher()
        val sending = launch { flusher.flush() }
        advanceTimeBy(500)

        database.serverDao().delete("s")
        sending.join()
        advanceUntilIdle()

        assertEquals(listOf(star(RemoteStarKind.Song, "t1"), star(RemoteStarKind.Song, "x")), calls())
        assertTrue(outbox.pending("other").isEmpty())
    }
}
