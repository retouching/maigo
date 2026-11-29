package party.maigo.music.core.data.home

import androidx.room.Room
import app.cash.turbine.test
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CategoryTile
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.model.home.QuickPick
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.GenreRefDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@Suppress("LargeClass") // one fixture shared by the refresh, session and section tests
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultHomeRepositoryTest {
    private val provider = FakeMusicProvider()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val clock = FakeClock(1_000_000L)
    private val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
    private val credentials = ServerCredentials("https://host.example", "user", "pass")
    private val credentialsCalls = AtomicInteger()
    private var onSecondSeries: () -> Unit = {}
    private var credentialsResult: AppResult<ServerCredentials> = AppResult.Success(credentials)
    private lateinit var database: MaigoDatabase
    private lateinit var repository: DefaultHomeRepository
    private lateinit var flusher: OutboxFlusher

    private val servers = object : ServerRepository {
        override fun observeCurrentServer() = throw UnsupportedOperationException()

        override suspend fun credentials(serverId: String): AppResult<ServerCredentials> {
            if (credentialsCalls.incrementAndGet() == 2) onSecondSeries()
            return credentialsResult
        }

        override suspend fun needsCleartextConsent(baseUrl: String): Boolean = throw UnsupportedOperationException()

        override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
            throw UnsupportedOperationException()

        override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
            throw UnsupportedOperationException()

        override suspend fun signOut(serverId: String): AppResult<Unit> {
            signOutCalls += serverId
            return AppResult.Success(Unit)
        }
    }

    private val signOutCalls = mutableListOf<String>()
    private val session = SessionEvents(servers, RecordingLogger())

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        val refresher = PageRefresher(
            servers,
            database.pageDao(),
            connectivity,
            reachability,
            session,
            clock,
            dispatchers,
            RecordingLogger()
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
            RecordingLogger()
        )
        repository = DefaultHomeRepository(database.homeDao(), provider, refresher, flusher, clock, dispatchers)
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 3))
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(albumsBy("f", 2, "ar-f"))
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(albums("n", 2) + albumsBy("l", 1, "ar-f"))
        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(albums("q", 2))
        provider.albumLists[AlbumListQuery.ByGenre("Jazz")] = AppResult.Success(albums("j", 2))
        provider.albumLists[AlbumListQuery.ByGenre("Folk")] = AppResult.Success(albums("k", 1))
        provider.genresResult.succeed(genres())
        provider.searchPageAnswer = { kind, _, _ ->
            AppResult.Success(if (kind == CatalogKind.Artist) CatalogPage(artists = artists()) else CatalogPage())
        }
        provider.starredResult = AppResult.Success(Starred2Dto())
        provider.playlistsResult = AppResult.Success(emptyList())
    }

    private fun genres() = listOf(
        GenreDto("Folk", songCount = 40, albumCount = 4),
        GenreDto("Jazz", songCount = 90, albumCount = 9),
        GenreDto("Blues", songCount = 20, albumCount = 2),
        GenreDto("Silent", songCount = 5, albumCount = 0),
        GenreDto("Rock", songCount = 30, albumCount = 3),
        GenreDto("Pop", songCount = 30, albumCount = 3),
        GenreDto("Soul", songCount = 30, albumCount = 3),
        GenreDto("Dub", songCount = 30, albumCount = 3),
        GenreDto("Funk", songCount = 30, albumCount = 1)
    )

    private fun artists() = listOf(
        ArtistDto(id = "ar1", name = "Zinc Owls", coverArt = "cov-ar1"),
        ArtistDto(id = "ar2", name = "Amber Foxes")
    )

    @After
    fun tearDown() = database.close()

    private fun albums(prefix: String, count: Int) = (1..count).map {
        AlbumDto(id = "$prefix$it", name = "Name $prefix$it", displayArtist = "Artist", coverArt = "cov-$prefix$it")
    }

    private fun albumsBy(prefix: String, count: Int, artistId: String) = albums(prefix, count).map {
        it.copy(artistId = artistId)
    }

    private fun song(id: String, playCount: Long = 0, played: String? = null, starred: String? = null) = SongDto(
        id = id,
        albumId = "al-$id",
        title = "Title $id",
        displayArtist = "Artist $id",
        coverArt = "cov-$id",
        playCount = playCount,
        played = played,
        starred = starred
    )

    private fun playlist(id: String, changed: String) = PlaylistDto(id = id, name = "PL $id", changed = changed)

    private fun starredTrack() =
        Starred2Dto(song = listOf(SongDto(id = "t1", title = "T", starred = "2025-01-01T00:00:00Z")))

    private fun calls() = provider.albumListRequests.size + provider.starredCalls + provider.playlistsCalls

    @Test
    fun `empty cache is flagged and has no tile`() = runTest {
        val home = repository.observeHome("s").first()
        assertTrue(home.isEmptyCache)
        assertTrue(home.tiles.isEmpty())
        assertTrue(home.recent.isEmpty())
    }

    @Test
    fun `an album card carries its first album artist, read for all the lists at once`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(
            listOf(
                AlbumDto(
                    id = "r1",
                    name = "R1",
                    displayArtist = "Duo",
                    artists = listOf(ArtistRefDto("ar-b", "B"), ArtistRefDto("ar-a", "A"))
                ),
                AlbumDto(id = "r2", name = "R2", displayArtist = "Solo", artistId = "ar-solo"),
                AlbumDto(id = "r3", name = "R3", displayArtist = "Nobody")
            )
        )
        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(
            listOf(AlbumDto(id = "q1", name = "Q1", displayArtist = "Duo", artistId = "ar-q"))
        )
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(
            listOf(AlbumDto(id = "f1", name = "F1", displayArtist = "Duo", artistId = "ar-f"))
        )
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(
            listOf(AlbumDto(id = "l1", name = "L1", displayArtist = "Duo", artistId = "ar-f"))
        )
        repository.refresh("s", force = false)

        val home = repository.observeHome("s").first()

        assertEquals(listOf("ar-f"), home.latestFromTopArtists.map { it.artistId })
        assertEquals(
            listOf("ar-b", "ar-solo", null),
            home.tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.artistId }
        )
        assertEquals(listOf("ar-q"), home.random.map { it.artistId })
    }

    @Test
    fun `refresh writes the three rows in order and observeHome reads them back`() = runTest {
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        val home = repository.observeHome("s").first()
        assertFalse(home.isEmptyCache)
        assertEquals(listOf("r1", "r2", "r3"), home.tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id })
        assertTrue(home.recent.isEmpty())
        assertEquals(listOf("l1"), home.latestFromTopArtists.map { it.id })
        assertEquals(listOf("n1", "n2"), home.newest.map { it.id })
        assertEquals(
            AlbumCard("l1", "Name l1", "Artist", CoverArt("s", "cov-l1"), "ar-f"),
            home.latestFromTopArtists.first()
        )
        assertEquals(
            setOf(
                AlbumListQuery.Recent,
                AlbumListQuery.Frequent,
                AlbumListQuery.Newest,
                AlbumListQuery.Random,
                AlbumListQuery.ByGenre("Jazz"),
                AlbumListQuery.ByGenre("Folk")
            ),
            provider.albumListRequests.map { it.first }.toSet()
        )
        assertTrue(provider.albumListRequests.all { it.third == 0 })
    }

    @Test
    fun `rows hold at most 20 albums`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 40))
        repository.refresh("s", force = false)
        assertEquals(20, repository.observeHome("s").first().recent.size)
    }

    @Test
    fun `tiles are favorites then playlists by change date then recent albums without duplicates`() = runTest {
        provider.starredResult = AppResult.Success(starredTrack())
        provider.playlistsResult = AppResult.Success(
            listOf(
                playlist("old", "2024-01-01T00:00:00Z"),
                playlist("new", "2025-06-01T00:00:00Z")
            )
        )
        provider.albumLists[AlbumListQuery.Recent] =
            AppResult.Success(albums("r", 3) + AlbumDto(id = "r1", name = "Name r1", coverArt = "cov-r1"))
        repository.refresh("s", force = false)
        val tiles = repository.observeHome("s").first().tiles
        assertEquals(
            listOf(
                HomeTile.Favorites,
                HomeTile.PlaylistTile("new", "PL new", null),
                HomeTile.PlaylistTile("old", "PL old", null),
                HomeTile.AlbumTile("r1", "Name r1", CoverArt("s", "cov-r1")),
                HomeTile.AlbumTile("r2", "Name r2", CoverArt("s", "cov-r2")),
                HomeTile.AlbumTile("r3", "Name r3", CoverArt("s", "cov-r3"))
            ),
            tiles
        )
    }

    @Test
    fun `tiles hold at most 8 entries and skip favorites without a starred track`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 20))
        repository.refresh("s", force = false)
        val tiles = repository.observeHome("s").first().tiles
        assertEquals(8, tiles.size)
        assertTrue(tiles.none { it is HomeTile.Favorites })
    }

    @Test
    fun `a favorite removed on the server drops the favorites tile`() = runTest {
        provider.starredResult = AppResult.Success(starredTrack())
        repository.refresh("s", force = false)
        assertTrue(repository.observeHome("s").first().tiles.first() is HomeTile.Favorites)
        provider.starredResult = AppResult.Success(Starred2Dto())
        repository.refresh("s", force = true)
        assertTrue(repository.observeHome("s").first().tiles.none { it is HomeTile.Favorites })
    }

    @Test
    fun `no emission mixes the list headers with rows from before the refresh`() = runTest {
        repository.observeHome("s").test {
            assertTrue(awaitItem().isEmptyCache)
            repository.refresh("s", force = false)
            val next = awaitItem()
            assertFalse(next.isEmptyCache)
            assertEquals(listOf("r1", "r2", "r3"), next.tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id })
            assertEquals(listOf("l1"), next.latestFromTopArtists.map { it.id })
            assertEquals(listOf("n1", "n2"), next.newest.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an empty library after a successful refresh is not an empty cache`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(emptyList())
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        val home = repository.observeHome("s").first()
        assertFalse(home.isEmptyCache)
        assertTrue(home.recent.isEmpty() && home.latestFromTopArtists.isEmpty() && home.newest.isEmpty())
        assertTrue(home.tiles.isEmpty())
        assertFalse(repository.isStale("s"))
    }

    @Test
    fun `a failing playlists call writes nothing`() = runTest {
        provider.playlistsResult = AppResult.Failure(DomainError.ServerError(500))
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), repository.refresh("s", force = false))
        assertTrue(repository.observeHome("s").first().isEmptyCache)
    }

    @Test
    fun `more than 8 playlists fill the grid with no album tile`() = runTest {
        provider.playlistsResult = AppResult.Success(
            (1..9).map { playlist("p$it", "2025-01-%02dT00:00:00Z".format(it)) }
        )
        repository.refresh("s", force = false)
        val tiles = repository.observeHome("s").first().tiles
        assertEquals(8, tiles.size)
        assertTrue(tiles.all { it is HomeTile.PlaylistTile })
        assertEquals("p9", (tiles.first() as HomeTile.PlaylistTile).id)
    }

    @Test
    fun `starred albums and artists alone give no favorites tile`() = runTest {
        provider.starredResult = AppResult.Success(
            Starred2Dto(
                artist = listOf(ArtistDto(id = "ar", name = "A", starred = "2025-01-01T00:00:00Z")),
                album = listOf(AlbumDto(id = "al", name = "B", starred = "2025-01-01T00:00:00Z"))
            )
        )
        repository.refresh("s", force = false)
        assertTrue(repository.observeHome("s").first().tiles.none { it is HomeTile.Favorites })
    }

    @Test
    fun `a failed refresh keeps the previous content`() = runTest {
        provider.starredResult = AppResult.Success(starredTrack())
        repository.refresh("s", force = false)
        val before = repository.observeHome("s").first()
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("x", 2))
        provider.starredResult = AppResult.Failure(DomainError.Timeout)
        clock.advanceBy(60_000L)
        assertEquals(AppResult.Failure(DomainError.Timeout), repository.refresh("s", force = true))
        assertEquals(before, repository.observeHome("s").first())
    }

    @Test
    fun `rows never repeat an album id`() = runTest {
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(
            albumsBy("l", 2, "ar-f") + AlbumDto(id = "l1", name = "Name l1", artistId = "ar-f", coverArt = "cov-l1")
        )
        repository.refresh("s", force = false)
        assertEquals(listOf("l1", "l2"), repository.observeHome("s").first().latestFromTopArtists.map { it.id })
    }

    @Test
    fun `a failing call writes nothing and returns its error`() = runTest {
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Failure(DomainError.Timeout)
        assertEquals(AppResult.Failure(DomainError.Timeout), repository.refresh("s", force = false))
        assertTrue(repository.observeHome("s").first().isEmptyCache)
        assertTrue(repository.isStale("s"))
    }

    @Test
    fun `a failing starred call writes nothing`() = runTest {
        provider.starredResult = AppResult.Failure(DomainError.Unauthorized)
        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refresh("s", force = false))
        assertTrue(repository.observeHome("s").first().isEmptyCache)
    }

    @Test
    fun `rejected credentials sign the server out once and send the event`() = runTest {
        provider.starredResult = AppResult.Failure(DomainError.Unauthorized)

        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refresh("s", force = false))

        assertEquals(listOf("s"), signOutCalls)
        assertEquals(SessionEvent.CredentialsRejected("https://host.example", "user"), session.events.first())
        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refresh("s", force = true))
        assertEquals(listOf("s"), signOutCalls)
        assertEquals(6, calls())
    }

    @Test
    fun `credentials failure is returned without call`() = runTest {
        credentialsResult = AppResult.Failure(DomainError.StorageError)
        assertEquals(AppResult.Failure(DomainError.StorageError), repository.refresh("s", force = false))
        assertEquals(0, calls())
    }

    @Test
    fun `a fresh cache makes no call`() = runTest {
        repository.refresh("s", force = false)
        val before = calls()
        clock.advanceBy(14 * 60_000L)
        assertFalse(repository.isStale("s"))
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertEquals(before, calls())
    }

    @Test
    fun `a cache older than 15 minutes is stale and refreshes`() = runTest {
        repository.refresh("s", force = false)
        val before = calls()
        clock.advanceBy(15 * 60_000L + 1)
        assertTrue(repository.isStale("s"))
        repository.refresh("s", force = false)
        assertTrue(calls() > before)
    }

    @Test
    fun `a missing list makes the cache stale`() = runTest {
        assertTrue(repository.isStale("s"))
    }

    @Test
    fun `force refreshes a fresh cache`() = runTest {
        repository.refresh("s", force = false)
        val before = calls()
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = true))
        assertEquals(before + 8, calls())
    }

    private fun home() = repository.observeHome("s")

    @Test
    fun `an album of the tiles is not in recent`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 12))
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals((1..8).map { "r$it" }, content.tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id })
        assertEquals((9..12).map { "r$it" }, content.recent.map { it.id })
    }

    @Test
    fun `an album shows in the first section that has it, in display order`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 12))
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(albumsBy("f", 1, "ar-f"))
        provider.albumLists[AlbumListQuery.Newest] =
            AppResult.Success(albumsBy("r", 12, "ar-f").drop(8) + albumsBy("l", 2, "ar-f") + albums("n", 1))
        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(albums("n", 1) + albums("q", 1))
        provider.albumLists[AlbumListQuery.ByGenre("Jazz")] = AppResult.Success(albums("q", 1) + albums("j", 1))
        provider.albumLists[AlbumListQuery.ByGenre("Folk")] = AppResult.Success(albums("j", 1) + albums("k", 1))
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals(listOf("r9", "r10", "r11", "r12"), content.recent.map { it.id })
        assertEquals(listOf("l1", "l2"), content.latestFromTopArtists.map { it.id })
        assertEquals(listOf("n1"), content.newest.map { it.id })
        assertEquals(listOf("q1"), content.random.map { it.id })
        assertEquals(listOf(listOf("j1"), listOf("k1")), content.genreRows.map { row -> row.albums.map { it.id } })
    }

    @Test
    fun `an album past the 20th of a list still gets its artist`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(
            albums("r", 30).map { if (it.id == "r25") it.copy(artistId = "ar-25") else it }
        )
        repository.refresh("s", force = false)
        val recent = home().first().recent
        assertEquals("ar-25", recent.single { it.id == "r25" }.artistId)
    }

    @Test
    fun `a playlist tile leaves one album tile less and Recent starts at the next album`() = runTest {
        provider.playlistsResult = AppResult.Success(listOf(playlist("p1", "2025-06-01T00:00:00Z")))
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 12))
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals(HomeTile.PlaylistTile("p1", "PL p1", null), content.tiles.first())
        assertEquals((1..7).map { "r$it" }, content.tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id })
        assertEquals((8..12).map { "r$it" }, content.recent.map { it.id })
    }

    @Test
    fun `a section hidden by the dedupe is empty`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 3))
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(albumsBy("f", 1, "ar-f"))
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(albumsBy("r", 2, "ar-f"))
        repository.refresh("s", force = false)
        val content = home().first()
        assertTrue(content.recent.isEmpty())
        assertTrue(content.latestFromTopArtists.isEmpty())
    }

    @Test
    fun `rows stay full after the dedupe when the lists hold enough albums`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("r", 30))
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(albumsBy("f", 1, "ar-f"))
        provider.albumLists[AlbumListQuery.Newest] =
            AppResult.Success(albumsBy("r", 28, "ar-f") + albumsBy("l", 20, "ar-f") + albums("n", 22))
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals((9..28).map { "r$it" }, content.recent.map { it.id })
        assertEquals((1..20).map { "l$it" }, content.latestFromTopArtists.map { it.id })
        assertEquals((1..20).map { "n$it" }, content.newest.map { it.id })
    }

    @Test
    fun `each list is fetched larger than its row so the dedupe leaves it full`() = runTest {
        repository.refresh("s", force = false)
        val sizes = provider.albumListRequests.associate { it.first to it.second }
        assertEquals(30, sizes[AlbumListQuery.Recent])
        assertEquals(50, sizes[AlbumListQuery.Frequent])
        assertEquals(300, sizes[AlbumListQuery.Newest])
        assertEquals(40, sizes[AlbumListQuery.Random])
        assertEquals(40, sizes[AlbumListQuery.ByGenre("Jazz")])
        assertEquals(40, sizes[AlbumListQuery.ByGenre("Folk")])
    }

    @Test
    fun `the quick picks are 100 random songs, played first, 25 kept and written with the home`() = runTest {
        provider.randomSongsResult = AppResult.Success(
            listOf(song("u1")) +
                (1..30).map { song("u${it + 1}") } +
                listOf(
                    song("p-old", playCount = 9, played = "2026-01-01T00:00:00Z"),
                    song("p-new", playCount = 1, played = "2026-11-20T10:00:00Z", starred = "2026-02-01T00:00:00Z")
                )
        )
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertEquals(listOf(100), provider.randomSongsRequests)
        val picks = home().first().quickPicks
        assertEquals(25, picks.size)
        assertEquals(listOf("p-new", "p-old", "u1", "u2"), picks.take(4).map { it.id })
        assertEquals(
            QuickPick("p-new", "Title p-new", "Artist p-new", CoverArt("s", "cov-p-new"), "al-p-new", true),
            picks.first()
        )
        assertFalse(picks[1].isFavorite)
    }

    @Test
    fun `a new account with no listen gets random songs in server order`() = runTest {
        provider.randomSongsResult = AppResult.Success((1..40).map { song("t$it") })
        repository.refresh("s", force = false)
        assertEquals((1..25).map { "t$it" }, home().first().quickPicks.map { it.id })
    }

    @Test
    fun `the cache is stale when only the picks or the latest header is missing`() = runTest {
        for (list in listOf("picks", "latest")) {
            repository.refresh("s", force = true)
            assertFalse(repository.isStale("s"))
            database.openHelper.writableDatabase.execSQL("DELETE FROM home_lists WHERE list = '$list'")
            assertTrue(repository.isStale("s"))
        }
    }

    @Test
    fun `an empty library gives no quick pick and the picks list is stamped`() = runTest {
        repository.refresh("s", force = false)
        assertTrue(home().first().quickPicks.isEmpty())
        assertFalse(repository.isStale("s"))
    }

    @Test
    fun `a failing random songs call writes nothing and keeps the previous picks and rows`() = runTest {
        provider.randomSongsResult = AppResult.Success(listOf(song("t1"), song("t2")))
        repository.refresh("s", force = false)
        val before = home().first()
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(albums("x", 2))
        provider.randomSongsResult = AppResult.Failure(DomainError.ServerError(500))
        clock.advanceBy(60_000L)
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), repository.refresh("s", force = true))
        assertEquals(before, home().first())
        assertEquals(listOf("t1", "t2"), before.quickPicks.map { it.id })
    }

    @Test
    fun `a refresh renews the picks`() = runTest {
        provider.randomSongsResult = AppResult.Success(listOf(song("t1"), song("t2")))
        repository.refresh("s", force = false)
        provider.randomSongsResult = AppResult.Success(listOf(song("t3")))
        clock.advanceBy(60_000L)
        repository.refresh("s", force = true)
        assertEquals(listOf("t3"), home().first().quickPicks.map { it.id })
    }

    @Test
    fun `the latest albums are the newest ones by the first artist of the most played albums`() = runTest {
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(
            listOf(
                AlbumDto(id = "f1", artists = listOf(ArtistRefDto("ar-1", "One"), ArtistRefDto("ar-9", "Nine"))),
                AlbumDto(id = "f2", artistId = "ar-2")
            )
        )
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Success(
            listOf(
                AlbumDto(id = "n1", artistId = "ar-3"),
                AlbumDto(id = "n2", artistId = "ar-2"),
                AlbumDto(id = "n3", artists = listOf(ArtistRefDto("ar-9", "Nine"), ArtistRefDto("ar-1", "One"))),
                AlbumDto(id = "n4", artists = listOf(ArtistRefDto("ar-1", "One")))
            )
        )
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals(listOf("n2", "n4"), content.latestFromTopArtists.map { it.id })
        assertEquals(listOf("n1", "n3"), content.newest.map { it.id })
    }

    @Test
    fun `a new account shows the category tiles, random first then the main genres`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(emptyList())
        repository.refresh("s", force = false)
        val content = home().first()
        assertTrue(content.tiles.isEmpty())
        assertEquals(
            listOf(CategoryTile.Random) +
                listOf("Jazz", "Folk", "Dub", "Pop", "Rock", "Soul", "Blues").map { CategoryTile.GenreTile(it) },
            content.categoryTiles
        )
    }

    @Test
    fun `the usual tiles come back with a favorite, a playlist or a recent album`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(emptyList())
        repository.refresh("s", force = false)
        assertTrue(home().first().categoryTiles.isNotEmpty())

        provider.starredResult = AppResult.Success(starredTrack())
        repository.refresh("s", force = true)
        assertEquals(listOf(HomeTile.Favorites), home().first().tiles)
        assertTrue(home().first().categoryTiles.isEmpty())

        provider.starredResult = AppResult.Success(Starred2Dto())
        provider.playlistsResult = AppResult.Success(listOf(playlist("p1", "2025-06-01T00:00:00Z")))
        repository.refresh("s", force = true)
        assertTrue(home().first().tiles.single() is HomeTile.PlaylistTile)
        assertTrue(home().first().categoryTiles.isEmpty())
    }

    @Test
    fun `a recent album alone is enough to hide the category tiles`() = runTest {
        repository.refresh("s", force = false)
        assertTrue(home().first().tiles.isNotEmpty())
        assertTrue(home().first().categoryTiles.isEmpty())
    }

    @Test
    fun `an empty cache has no category tile`() = runTest {
        assertTrue(home().first().categoryTiles.isEmpty())
    }

    @Test
    fun `the default sections come from random, the artists and the two main genres`() = runTest {
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals(listOf("q1", "q2"), content.random.map { it.id })
        assertEquals(
            listOf(ArtistCard("ar1", "Zinc Owls", CoverArt("s", "cov-ar1")), ArtistCard("ar2", "Amber Foxes", null)),
            content.artists
        )
        assertEquals(listOf("Jazz", "Folk"), content.genreRows.map { it.name })
        assertEquals(listOf("j1", "j2"), content.genreRows[0].albums.map { it.id })
        assertEquals(
            GenreRow("Folk", listOf(AlbumCard("k1", "Name k1", "Artist", CoverArt("s", "cov-k1")))),
            content.genreRows[1]
        )
        assertTrue(provider.callLog.contains(listOf("searchPage", CatalogKind.Artist, 0, 20)))
        assertTrue(provider.albumListRequests.all { it.third == 0 })
    }

    @Test
    fun `an empty section is absent`() = runTest {
        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(emptyList())
        provider.albumLists[AlbumListQuery.ByGenre("Folk")] = AppResult.Success(emptyList())
        provider.searchPageAnswer = { _, _, _ -> AppResult.Success(CatalogPage()) }
        repository.refresh("s", force = false)
        val content = home().first()
        assertTrue(content.random.isEmpty())
        assertTrue(content.artists.isEmpty())
        assertEquals(listOf("Jazz"), content.genreRows.map { it.name })
    }

    @Test
    fun `an account with one genre only gets one carousel`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Success(emptyList())
        provider.genresResult.succeed(listOf(GenreDto("Jazz", songCount = 9, albumCount = 1), GenreDto("", 1, 1)))
        repository.refresh("s", force = false)
        val content = home().first()
        assertEquals(listOf("Jazz"), content.genreRows.map { it.name })
        assertEquals(listOf(CategoryTile.Random, CategoryTile.GenreTile("Jazz")), content.categoryTiles)
    }

    @Test
    fun `a failing genre call writes nothing`() = runTest {
        provider.albumLists[AlbumListQuery.ByGenre("Folk")] = AppResult.Failure(DomainError.ServerError(500))
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), repository.refresh("s", force = false))
        assertTrue(home().first().isEmptyCache)
        assertTrue(repository.isStale("s"))
    }

    @Test
    fun `a failing genres call or artists call writes nothing`() = runTest {
        provider.genresResult.fail(DomainError.Timeout)
        assertEquals(AppResult.Failure(DomainError.Timeout), repository.refresh("s", force = false))
        assertTrue(provider.albumListRequests.none { it.first is AlbumListQuery.ByGenre })
        assertTrue(home().first().isEmptyCache)

        provider.genresResult.succeed(genres())
        provider.searchPageAnswer = { _, _, _ -> AppResult.Failure(DomainError.ServerError(500)) }
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), repository.refresh("s", force = false))
        assertTrue(provider.albumListRequests.none { it.first is AlbumListQuery.ByGenre })
        assertTrue(home().first().isEmptyCache)
    }

    @Test
    fun `a network failure of a genre call reports the server unreachable`() = runTest {
        provider.albumLists[AlbumListQuery.ByGenre("Jazz")] = AppResult.Failure(DomainError.Unreachable)
        repository.refresh("s", force = false)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `random is renewed by each successful refresh`() = runTest {
        repository.refresh("s", force = false)
        assertEquals(listOf("q1", "q2"), home().first().random.map { it.id })

        provider.albumLists[AlbumListQuery.Random] = AppResult.Success(albums("w", 3))
        repository.refresh("s", force = true)
        assertEquals(listOf("w1", "w2", "w3"), home().first().random.map { it.id })

        provider.albumLists[AlbumListQuery.Random] = AppResult.Failure(DomainError.Timeout)
        repository.refresh("s", force = true)
        assertEquals(listOf("w1", "w2", "w3"), home().first().random.map { it.id })
    }

    @Test
    fun `the carousels stay the refreshed ones when a library counter changes after`() = runTest {
        repository.refresh("s", force = false)
        database.catalogDao().upsertGenres(listOf(GenreEntity("s", "Blues", albumCount = 50, songCount = 500)))
        assertEquals(listOf("Jazz", "Folk"), home().first().genreRows.map { it.name })
    }

    @Test
    fun `the genre carousels follow the genres of the last refresh`() = runTest {
        repository.refresh("s", force = false)
        provider.genresResult.succeed(listOf(GenreDto("Blues", songCount = 20, albumCount = 8)) + genres())
        provider.albumLists[AlbumListQuery.ByGenre("Blues")] = AppResult.Success(albums("b", 1))
        repository.refresh("s", force = true)
        assertEquals(listOf("Jazz", "Blues"), home().first().genreRows.map { it.name })
    }

    @Test
    fun `a pending favorite is kept over the lists, the artists and the starred answer`() = runTest {
        repository.refresh("s", force = false)
        database.outboxDao().starOptimistically("s", StarKind.ALBUM, "q1", starred = true, now = 77)
        database.outboxDao().starOptimistically("s", StarKind.ARTIST, "ar1", starred = true, now = 78)
        database.outboxDao().starOptimistically("s", StarKind.ALBUM, "j1", starred = true, now = 80)

        provider.starredResult = AppResult.Success(Starred2Dto())
        repository.refresh("s", force = true)

        assertEquals(77L, database.catalogDao().getAlbums("s").single { it.id == "q1" }.starredAt)
        assertEquals(78L, database.catalogDao().getArtists("s").single { it.id == "ar1" }.starredAt)
        assertEquals(80L, database.catalogDao().getAlbums("s").single { it.id == "j1" }.starredAt)
    }

    @Test
    fun `the genre counters survive a starred album written with a genre link`() = runTest {
        provider.starredResult = AppResult.Success(
            Starred2Dto(
                album = listOf(
                    AlbumDto(
                        id = "sa1",
                        name = "Name sa1",
                        genre = "Jazz",
                        genres = listOf(GenreRefDto("Jazz")),
                        starred = "2025-01-01T00:00:00Z"
                    )
                )
            )
        )
        repository.refresh("s", force = false)
        repository.refresh("s", force = true)
        val jazz = database.catalogDao().getGenres("s").single { it.id == "Jazz" }
        assertEquals(9, jazz.albumCount)
        assertEquals(90, jazz.songCount)
    }

    @Test
    fun `a refresh that saw a favorite settle meanwhile is written but stays stale`() = runTest {
        database.outboxDao().enqueue("s", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 5)
        val gate = CompletableDeferred<Unit>()
        provider.starredGate = gate
        val refresh = parked(force = true)
        withContext(Dispatchers.Default) { withTimeout(5_000L) { while (provider.starredCalls < 1) delay(5L) } }

        flusher.flush()
        gate.complete(Unit)

        assertEquals(AppResult.Success(Unit), refresh.await())
        assertEquals(1L, flusher.settled())
        assertEquals(
            listOf("r1", "r2", "r3"),
            home().first().tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id }
        )
        assertTrue(repository.isStale("s"))
    }

    @Test
    fun `a refresh that saw nothing settle is fresh`() = runTest {
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = true))
        assertFalse(repository.isStale("s"))
    }

    /** The freshness check reads Room on its own thread: the calls arrive in real time, not on the test clock. */
    private suspend fun awaitCredentials(count: Int) = withContext(Dispatchers.Default) {
        withTimeout(5_000L) { while (credentialsCalls.get() < count) delay(5L) }
    }

    private suspend fun awaitRequests(count: Int) = withContext(Dispatchers.Default) {
        withTimeout(5_000L) { while (provider.albumListRequests.size < count) delay(5L) }
    }

    /** Bounded real wait, long enough for a second call that was not blocked to reach the server. */
    private suspend fun settle() = withContext(Dispatchers.Default) { delay(SETTLE_MILLIS) }

    private fun CoroutineScope.parked(force: Boolean) =
        async(start = CoroutineStart.UNDISPATCHED) { repository.refresh("s", force) }

    /** Parks a first refresh at the closed gate, then starts a second one and checks it only waits for the lock. */
    private suspend fun CoroutineScope.parkedPair(
        force: Boolean
    ): Pair<Deferred<AppResult<Unit>>, Deferred<AppResult<Unit>>> {
        val first = parked(force)
        awaitCredentials(1)
        awaitRequests(FIRST_SERIES)
        val second = parked(force)
        settle()
        assertEquals(1, credentialsCalls.get())
        assertEquals(FIRST_SERIES, provider.albumListRequests.size)
        assertTrue(first.isActive && second.isActive)
        return first to second
    }

    @Test
    fun `two simultaneous refreshes make one series of calls`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        val (first, second) = parkedPair(force = false)
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(1, credentialsCalls.get())
        assertEquals(FIRST_SERIES + 2, provider.albumListRequests.size)
        assertEquals(1, provider.starredCalls)
        assertEquals(1, provider.playlistsCalls)
    }

    @Test
    fun `a forced refresh that waited for a successful one does not repeat the calls`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        val (first, second) = parkedPair(force = true)
        gate.complete(Unit)
        first.await()
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(1, credentialsCalls.get())
        assertEquals(FIRST_SERIES + 2, provider.albumListRequests.size)
    }

    @Test
    fun `a waiting refresh retries when the first one failed`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Failure(DomainError.ServerError(500))
        val (first, second) = parkedPair(force = false)
        gate.complete(Unit)
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), first.await())
        assertEquals(AppResult.Failure(DomainError.ServerError(500)), second.await())
        assertEquals(2, credentialsCalls.get())
        assertEquals(2 * FIRST_SERIES, provider.albumListRequests.size)
    }

    @Test
    fun `a waiting refresh does not repeat a call that failed on the network`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Failure(DomainError.Unreachable)
        val (first, second) = parkedPair(force = false)
        gate.complete(Unit)
        assertEquals(AppResult.Failure(DomainError.Unreachable), first.await())
        assertEquals(AppResult.Failure(DomainError.Unreachable), second.await())
        assertEquals(1, credentialsCalls.get())
        assertEquals(FIRST_SERIES, provider.albumListRequests.size)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a forced refresh that waited for a network failure does not repeat the calls`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Failure(DomainError.Timeout)
        val (first, second) = parkedPair(force = true)
        gate.complete(Unit)
        assertEquals(AppResult.Failure(DomainError.Timeout), first.await())
        assertEquals(AppResult.Failure(DomainError.Timeout), second.await())
        assertEquals(1, credentialsCalls.get())
    }

    @Test
    fun `a waiter calls the server again when the network came back while the failed series ran`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        provider.albumLists[AlbumListQuery.Frequent] = AppResult.Failure(DomainError.Timeout)
        val first = parked(force = true)
        awaitCredentials(1)
        awaitRequests(FIRST_SERIES)
        connectivity.setOnline(false)
        connectivity.setOnline(true)
        val second = parked(force = true)
        settle()
        onSecondSeries = { provider.albumLists[AlbumListQuery.Frequent] = AppResult.Success(albums("f", 2)) }
        gate.complete(Unit)
        assertEquals(AppResult.Failure(DomainError.Timeout), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        assertEquals(2, credentialsCalls.get())
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `an answer that comes after the refresh was cancelled does not mark the next server`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        provider.albumListIgnoresCancellation = true
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Failure(DomainError.Unreachable)
        val refresh = parked(force = true)
        awaitCredentials(1)
        awaitRequests(FIRST_SERIES)
        refresh.cancel()
        gate.complete(Unit)
        refresh.join()
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a network failure on a later call is reported even when an earlier call fails otherwise`() = runTest {
        provider.albumLists[AlbumListQuery.Recent] = AppResult.Failure(DomainError.Unauthorized)
        provider.playlistsResult = AppResult.Failure(DomainError.Unreachable)
        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refresh("s", force = false))
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a refresh that times out reports the server unreachable`() = runTest {
        provider.starredResult = AppResult.Failure(DomainError.Timeout)
        repository.refresh("s", force = false)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `cancelling the refresh that holds the lock releases it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        provider.albumListGate = gate
        val (first, second) = parkedPair(force = false)
        first.cancel()
        awaitCredentials(2)
        awaitRequests(2 * FIRST_SERIES)
        assertTrue(second.isActive)
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), second.await())
        assertFalse(repository.isStale("s"))
    }

    @Test
    fun `offline returns NetworkUnavailable without call`() = runTest {
        connectivity.setOnline(false)
        assertEquals(AppResult.Failure(DomainError.NetworkUnavailable), repository.refresh("s", force = true))
        assertEquals(0, calls())
    }

    @Test
    fun `offline with a fresh cache is a success without call`() = runTest {
        repository.refresh("s", force = false)
        val before = calls()
        connectivity.setOnline(false)
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertEquals(before, calls())
    }

    @Test
    fun `a refresh that reaches the server clears the unreachable state`() = runTest {
        reachability.reportFailure(DomainError.Unreachable)
        repository.refresh("s", force = true)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a refresh that fails on the network reports the server unreachable`() = runTest {
        provider.albumLists[AlbumListQuery.Newest] = AppResult.Failure(DomainError.Unreachable)
        repository.refresh("s", force = false)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a failure about the network on any call is enough`() = runTest {
        provider.playlistsResult = AppResult.Failure(DomainError.NetworkUnavailable)
        repository.refresh("s", force = false)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `an unauthorized refresh does not touch the unreachable state`() = runTest {
        provider.starredResult = AppResult.Failure(DomainError.Unauthorized)
        repository.refresh("s", force = false)
        assertFalse(reachability.unreachable.value)
        reachability.reportFailure(DomainError.Unreachable)
        repository.refresh("s", force = true)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `forbidden and server errors keep an unreachable server unreachable`() = runTest {
        reachability.reportFailure(DomainError.Unreachable)
        provider.starredResult = AppResult.Failure(DomainError.Forbidden)
        repository.refresh("s", force = true)
        assertTrue(reachability.unreachable.value)
        provider.starredResult = AppResult.Failure(DomainError.ServerError(500))
        repository.refresh("s", force = true)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a refresh without call because of the missing network does not report anything`() = runTest {
        connectivity.setOnline(false)
        repository.refresh("s", force = true)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a silent refresh with a fresh cache still calls the server while it is unreachable`() = runTest {
        repository.refresh("s", force = false)
        reachability.reportFailure(DomainError.Unreachable)
        val before = calls()
        assertEquals(AppResult.Success(Unit), repository.refresh("s", force = false))
        assertTrue(calls() > before)
        assertFalse(reachability.unreachable.value)
    }

    private companion object {
        const val SETTLE_MILLIS = 300L

        /** The album list calls sent before the genres are known: recent, frequent, newest and random. */
        const val FIRST_SERIES = 4
    }
}
