package party.maigo.music.core.data.favorites

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteArtistRef
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.network.StarKind as RemoteStarKind
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultFavoritesRepositoryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val dispatchers = TestDispatcherProvider(dispatcher)
    private val provider = FakeMusicProvider()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val servers = FakeSessionServerRepository()
    private val logger = RecordingLogger()
    private val session = SessionEvents(servers, logger)
    private val clock = FakeClock(NOW)
    private lateinit var database: MaigoDatabase

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        provider.starredResult = AppResult.Success(starred)
    }

    @After
    fun tearDown() = database.close()

    private val starred = Starred2Dto(
        artist = listOf(
            ArtistDto(
                id = "ar1",
                name = "Zinc Owls",
                albumCount = 2,
                starred = "2025-01-03T00:00:00Z",
                coverArt = "c-ar1"
            ),
            ArtistDto(id = "ar2", name = "Amber Kites", albumCount = 1, starred = "2025-01-01T00:00:00Z")
        ),
        album = listOf(
            AlbumDto(
                id = "al1",
                name = "Quiet Harbour",
                displayArtist = "Zinc Owls",
                year = 2021,
                duration = 600,
                starred = "2025-01-02T00:00:00Z",
                coverArt = "c-al1"
            ),
            AlbumDto(
                id = "al2",
                name = "Blue Field",
                displayArtist = "Amber Kites",
                duration = 300,
                starred = "2025-01-04T00:00:00Z"
            )
        ),
        song = listOf(
            SongDto(
                id = "t1",
                title = "Paper Lanterns",
                albumId = "al1",
                displayArtist = "Zinc Owls",
                duration = 200,
                starred = "2025-01-01T00:00:00Z",
                coverArt = "c-t1"
            ),
            SongDto(id = "t2", title = "Glass River", duration = 100, starred = "2025-01-05T00:00:00Z")
        )
    )

    private lateinit var flusher: OutboxFlusher

    private fun TestScope.repository(): DefaultFavoritesRepository {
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
        flusher = OutboxFlusher(
            backgroundScope,
            database.outboxDao(),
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
        return DefaultFavoritesRepository(
            database.favoritesDao(),
            database.outboxDao(),
            provider,
            refresher,
            flusher,
            clock,
            dispatchers
        )
    }

    private val starStamp = "2025-01-06T00:00:00Z"

    private fun day(day: Int) = 1_735_689_600_000L + (day - 1) * 86_400_000L

    @Test
    fun `tracks are read from the cache, latest first or by title`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)

        val recent = repository.observeTracks("s", FavoritesSort.RecentlyAdded).first()
        val byName = repository.observeTracks("s", FavoritesSort.AToZ).first()

        val starredState = FavoriteState(starred = true, pending = false)
        assertEquals(
            listOf(
                FavoriteTrack("t2", "Glass River", "", null, 100_000L, null, starredState),
                FavoriteTrack("t1", "Paper Lanterns", "Zinc Owls", "al1", 200_000L, CoverArt("s", "c-t1"), starredState)
            ),
            recent
        )
        assertEquals(listOf("t2", "t1"), byName.map { it.id })
    }

    @Test
    fun `a refresh stores the artist links so the lists can open the artist`() = runTest(dispatcher) {
        provider.starredResult = AppResult.Success(
            Starred2Dto(
                artist = listOf(
                    ArtistDto(id = "ar1", name = "Zinc Owls", albumCount = 1, starred = "2025-01-03T00:00:00Z")
                ),
                album = listOf(
                    AlbumDto(id = "al1", name = "Quiet Harbour", artistId = "ar1", starred = "2025-01-02T00:00:00Z")
                ),
                song = listOf(
                    SongDto(
                        id = "t1",
                        title = "Paper Lanterns",
                        albumId = "al1",
                        artists = listOf(ArtistRefDto("ar1", "Zinc Owls"), ArtistRefDto("ar7", "Guest")),
                        starred = "2025-01-01T00:00:00Z"
                    )
                )
            )
        )
        val repository = repository()
        repository.refresh("s", force = false)

        assertEquals(
            listOf(FavoriteArtistRef("ar1", "Zinc Owls"), FavoriteArtistRef("ar7", "")),
            repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().single().artists
        )
        assertEquals("ar1", repository.observeAlbums("s", FavoritesSort.RecentlyAdded).first().single().artistId)
    }

    @Test
    fun `a refresh keeps the album of a stored track and the genre counters, and links the genres`() =
        runTest(dispatcher) {
            val catalog = database.catalogDao()
            catalog.upsertGenres(listOf(GenreEntity("s", "Rock", albumCount = 7, songCount = 42)))
            val stored = SongDto(id = "t2", title = "Glass River", albumId = "al9", duration = 100)
            catalog.upsertTracks(listOf(CatalogMapper(clock).song("s", stored).track))
            provider.starredResult = AppResult.Success(
                Starred2Dto(
                    album = listOf(AlbumDto(id = "al1", name = "Quiet Harbour", genre = "Rock", starred = starStamp)),
                    song = listOf(SongDto(id = "t2", title = "Glass River", genre = "Rock", starred = starStamp))
                )
            )
            val repository = repository()

            repository.refresh("s", force = false)

            assertEquals("al9", repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().single().albumId)
            val rock = catalog.getGenres("s").single { it.id == "Rock" }
            assertEquals(7, rock.albumCount)
            assertEquals(42, rock.songCount)
            assertEquals(listOf("Rock"), catalog.getAlbumGenres("s").map { it.genreId })
            assertEquals(listOf("Rock"), catalog.getTrackGenres("s").map { it.genreId })
        }

    @Test
    fun `the favorites are fetched once a refresh stamped the page, not before and not once the stamp is gone`() =
        runTest(dispatcher) {
            val repository = repository()
            assertEquals(false, repository.observeFetched("s").first())

            repository.refresh("s", force = false)
            assertEquals(true, repository.observeFetched("s").first())

            database.pageDao().deleteKeysWithPrefix("s", PageKey.FAVORITES)
            assertEquals(false, repository.observeFetched("s").first())
        }

    @Test
    fun `albums and artists are read from the cache in both orders`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)

        assertEquals(
            listOf("al2", "al1"),
            repository.observeAlbums("s", FavoritesSort.RecentlyAdded).first().map { it.id }
        )
        val albums = repository.observeAlbums("s", FavoritesSort.AToZ).first()
        assertEquals(
            FavoriteAlbum(
                "al1",
                "Quiet Harbour",
                "Zinc Owls",
                2021,
                CoverArt("s", "c-al1"),
                FavoriteState(true, false)
            ),
            albums.last()
        )
        assertEquals(listOf("al2", "al1"), albums.map { it.id })
        assertEquals(
            listOf("ar1", "ar2"),
            repository.observeArtists("s", FavoritesSort.RecentlyAdded).first().map { it.id }
        )
        val artists = repository.observeArtists("s", FavoritesSort.AToZ).first()
        assertEquals(listOf("ar2", "ar1"), artists.map { it.id })
        assertEquals(
            FavoriteArtist("ar1", "Zinc Owls", 2, CoverArt("s", "c-ar1"), FavoriteState(true, false)),
            artists.last()
        )
    }

    @Test
    fun `the summary counts each kind and adds the durations`() = runTest(dispatcher) {
        val repository = repository()
        assertEquals(FavoritesSummary.Empty, repository.observeSummary("s", FavoriteKind.Track).first())

        repository.refresh("s", force = false)

        assertEquals(FavoritesSummary(2, 300_000L), repository.observeSummary("s", FavoriteKind.Track).first())
        assertEquals(FavoritesSummary(2, 900_000L), repository.observeSummary("s", FavoriteKind.Album).first())
        assertEquals(FavoritesSummary(2, 0L), repository.observeSummary("s", FavoriteKind.Artist).first())
    }

    @Test
    fun `a toggle shows at once, is pending, then is sent and settles`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)

        repository.observeState("s", FavoriteKind.Album, "al1").test {
            assertEquals(FavoriteState(starred = true, pending = false), awaitItem())

            assertEquals(AppResult.Success(Unit), repository.toggle("s", FavoriteKind.Album, "al1"))
            assertEquals(FavoriteState(starred = false, pending = true), awaitItem())

            assertEquals(FavoriteState(starred = false, pending = false), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(listOf("unstar", RemoteStarKind.Album, "al1")), provider.callLog.toList())
    }

    @Test
    fun `a removal leaves the list at once and an addition offline comes first`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        // al1 is unstarred on the server; its row stays in the cache.
        provider.starredResult = AppResult.Success(starred.copy(album = starred.album.drop(1)))
        repository.refresh("s", force = true)
        connectivity.setOnline(false)
        clock.set(day(10))

        repository.toggle("s", FavoriteKind.Track, "t2")
        assertEquals(listOf("t1"), repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().map { it.id })

        repository.toggle("s", FavoriteKind.Track, "t2")
        assertEquals(
            listOf("t2" to FavoriteState(true, false), "t1" to FavoriteState(true, false)),
            repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().map { it.id to it.state }
        )

        repository.toggle("s", FavoriteKind.Album, "al1")
        assertEquals(
            listOf("al1" to FavoriteState(true, true), "al2" to FavoriteState(true, false)),
            repository.observeAlbums("s", FavoritesSort.RecentlyAdded).first().map { it.id to it.state }
        )
        advanceUntilIdle()
        assertTrue(provider.callLog.isEmpty())
    }

    @Test
    fun `a toggle offline is kept for later`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        connectivity.setOnline(false)

        repository.toggle("s", FavoriteKind.Track, "t1")
        advanceUntilIdle()

        assertTrue(provider.callLog.isEmpty())
        assertEquals(
            FavoriteState(starred = false, pending = true),
            repository.observeState("s", FavoriteKind.Track, "t1").first()
        )
    }

    @Test
    fun `refresh fetches the favorites once while fresh and again when forced`() = runTest(dispatcher) {
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertEquals(1, provider.starredCalls)
        assertEquals(NOW, database.pageDao().fetch("s", PageKey.FAVORITES)?.fetchedAt)

        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = true))
        assertEquals(2, provider.starredCalls)

        clock.advanceBy(PageRefresher.MAX_AGE_MILLIS + 1)
        repository.refresh("s", force = false)
        assertEquals(3, provider.starredCalls)
    }

    @Test
    fun `refresh replaces the stars removed on the server`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        provider.starredResult = AppResult.Success(starred.copy(song = starred.song.take(1)))

        repository.refresh("s", force = true)

        assertEquals(listOf("t1"), repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().map { it.id })
    }

    @Test
    fun `refresh keeps the changes still waiting to be sent`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        connectivity.setOnline(false)
        repository.toggle("s", FavoriteKind.Track, "t1")
        repository.toggle("s", FavoriteKind.Album, "al2")
        connectivity.setOnline(true)
        // The flusher has not sent them yet when the refresh lands.
        provider.starResult.delayMs = 60_000
        provider.unstarResult.delayMs = 60_000

        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = true))

        assertEquals(listOf("t2"), repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().map { it.id })
        assertEquals(listOf("al1"), repository.observeAlbums("s", FavoritesSort.RecentlyAdded).first().map { it.id })
    }

    @Test
    fun `refresh offline answers without a call and keeps the cache`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        connectivity.setOnline(false)

        assertEquals(
            AppResult.Failure(DomainError.NetworkUnavailable),
            repository.refresh("s", force = true)
        )
        assertEquals(1, provider.starredCalls)
        assertEquals(2, repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().size)
    }

    @Test
    fun `a failed refresh writes nothing`() = runTest(dispatcher) {
        val repository = repository()
        repository.refresh("s", force = false)
        provider.starredResult = AppResult.Failure(DomainError.ServerError(0))

        assertEquals(AppResult.Failure(DomainError.ServerError(0)), repository.refresh("s", force = true))
        assertEquals(2, repository.observeTracks("s", FavoritesSort.RecentlyAdded).first().size)
    }

    @Test
    fun `rejected credentials on refresh sign the server out`() = runTest(dispatcher) {
        val repository = repository()
        provider.starredResult = AppResult.Failure(DomainError.Unauthorized)

        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refresh("s", force = false))
        assertEquals(listOf("s"), servers.signOutCalls)
    }

    @Test
    fun `a toggle that cannot be stored is a storage error`() = runTest(dispatcher) {
        val repository = repository()
        database.close()

        val result = repository.toggle("s", FavoriteKind.Track, "t1")

        assertEquals(AppResult.Failure(DomainError.StorageError), result)
    }

    @Test
    fun `a refresh that overlapped a send writes but leaves the page stale`() = runTest(dispatcher) {
        val repository = repository()
        // t1 is not starred on the server.
        provider.starredResult = AppResult.Success(starred.copy(song = starred.song.drop(1)))
        repository.refresh("s", force = false)
        val gate = CompletableDeferred<Unit>()
        provider.starredGate = gate
        val refreshing = async { repository.refresh("s", force = true) }
        runCurrent()
        assertEquals(2, provider.starredCalls)

        // Starred and sent while the answer, read before the star landed, is on its way.
        val settled = flusher.settled()
        repository.toggle("s", FavoriteKind.Track, "t1")
        flusher.flush()
        assertEquals(settled + 1, flusher.settled())
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), refreshing.await())

        assertNull(database.pageDao().fetch("s", PageKey.FAVORITES))
        provider.starredGate = null
        provider.starredResult = AppResult.Success(starred)
        repository.refresh("s", force = false)
        assertEquals(3, provider.starredCalls)
        val tracks = repository.observeTracks("s", FavoritesSort.RecentlyAdded).first()
        assertEquals(listOf("t2", "t1"), tracks.map { it.id })
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
