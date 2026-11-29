package party.maigo.music.core.data.library

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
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
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.library.LibraryQueryBuilder
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.AlbumItem
import party.maigo.music.core.model.library.ArtistItem
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibraryItem
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryTrackItem
import party.maigo.music.core.model.library.PlaylistItem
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
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultLibraryRepositoryTest {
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
    }

    @After
    fun tearDown() = database.close()

    private fun TestScope.repository(): DefaultLibraryRepository {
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
        val flusher = OutboxFlusher(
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
        return DefaultLibraryRepository(
            database.libraryDao(),
            database.pageDao(),
            provider,
            refresher,
            flusher,
            ConnectivityStatus(connectivity, reachability),
            connectivity,
            clock,
            dispatchers
        )
    }

    /** Every item of the list once it is complete: the background loading ran to its end, the sort applied. */
    private suspend fun TestScope.loaded(
        repository: DefaultLibraryRepository,
        tab: LibraryTab,
        sort: LibrarySort = LibrarySort.AToZ,
        filters: LibraryFilters = LibraryFilters.None
    ): List<LibraryItem> {
        val collecting = backgroundScope.launch { repository.pages("s", tab, sort, filters).collect {} }
        repository.observeListState("s", tab, sort, filters).first { it.complete }
        collecting.cancel()
        return repository.pages("s", tab, sort, filters).asSnapshot()
    }

    private fun song(id: String, title: String) =
        SongDto(id = id, title = title, albumId = "al1", displayArtist = "Zinc Owls", duration = 60)

    private fun album(id: String, name: String, year: Int? = null, genre: String? = null, starred: String? = null) =
        AlbumDto(
            id = id,
            name = name,
            displayArtist = "Zinc Owls",
            artists = listOf(ArtistRefDto("ar1", "Zinc Owls")),
            year = year,
            genres = listOfNotNull(genre).map { GenreRefDto(it) },
            coverArt = "c-$id",
            starred = starred
        )

    private fun cachedAlbum(id: String, name: String) = AlbumEntity(
        serverId = "s", id = id, name = name, nameNorm = name.lowercase(), sortName = null, displayArtist = "Grey Fern",
        displayArtistNorm = "grey fern", year = 2001, genre = null, songCount = 1, durationMs = 1, playCount = 0,
        playedAt = null, createdAt = null, starredAt = null, coverArtId = null, musicBrainzId = null,
        isCompilation = false, fetchedAt = 1
    )

    @Test
    fun `the albums come from the server list of the sort and read from Room`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(
            listOf(album("al2", "Amber", 2020, starred = "2025-01-01T00:00:00Z"), album("al1", "Birch"))
        )

        val items = repository().pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()

        assertEquals(
            listOf(
                AlbumItem("al2", "Amber", "Zinc Owls", "ar1", 2020, CoverArt("s", "c-al2"), favorite = true),
                AlbumItem("al1", "Birch", "Zinc Owls", "ar1", null, CoverArt("s", "c-al1"), favorite = false)
            ),
            items
        )
        assertEquals(1, provider.albumListRequests.size)
    }

    @Test
    fun `offline with nothing loaded for the list, the whole cache shows without any call`() = runTest(dispatcher) {
        database.catalogDao().upsertAlbums(listOf(cachedAlbum("x2", "Willow"), cachedAlbum("x1", "Aspen")))
        connectivity.setOnline(false)
        val repository = repository()

        val items = repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()

        assertEquals(listOf("x1", "x2"), items.map { it.id })
        assertEquals(0, provider.albumListRequests.size)
        assertEquals(
            LibraryListState(LibraryMode.Cache, complete = true, sortApplied = true, count = 2),
            repository.observeListState("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).first()
        )
    }

    @Test
    fun `offline with the list loaded before, only its rows show`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(listOf(album("al1", "Birch")))
        val repository = repository()
        repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()
        database.catalogDao().upsertAlbums(listOf(cachedAlbum("x1", "Aspen")))
        connectivity.setOnline(false)

        val items = repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()

        assertEquals(listOf("al1"), items.map { it.id })
        assertEquals(1, provider.albumListRequests.size)
        // The footer counts the rows the list shows, not the whole cache.
        val state = repository.observeListState("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).first()
        assertEquals(LibraryMode.Remote, state.mode)
        assertEquals(1, state.count)
    }

    @Test
    fun `an unreachable server with nothing loaded is still asked, so a pull can clear the banner`() =
        runTest(dispatcher) {
            provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(listOf(album("al1", "Birch")))
            reachability.reportFailure(DomainError.Unreachable)
            val repository = repository()

            val items = repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()

            assertEquals(listOf("al1"), items.map { it.id })
            assertEquals(1, provider.albumListRequests.size)
            assertFalse(reachability.unreachable.value)
        }

    @Test
    fun `two genres are loaded one after the other and the other filters apply in Room`() = runTest(dispatcher) {
        provider.albumListAnswer = { query, _, offset ->
            val genre = (query as AlbumListQuery.ByGenre).genre
            AppResult.Success(
                if (offset > 0) {
                    emptyList()
                } else {
                    listOf(
                        album("$genre-1", "$genre one", 2012, genre, starred = "2025-01-01T00:00:00Z"),
                        album("$genre-2", "$genre two", 1990, genre, starred = "2025-01-01T00:00:00Z"),
                        album("$genre-3", "$genre three", 2015, genre)
                    )
                }
            )
        }

        val items = loaded(
            repository(),
            LibraryTab.Albums,
            filters = LibraryFilters(
                favoritesOnly = true,
                decades = setOf(Decade.Y2010s),
                genres = setOf("Rock", "Jazz")
            )
        )

        assertEquals(listOf("Jazz-1", "Rock-1"), items.map { it.id })
        assertEquals(
            listOf("Jazz", "Rock"),
            provider.albumListRequests.map {
                (it.first as AlbumListQuery.ByGenre).genre
            }.distinct()
        )
    }

    @Test
    fun `tracks show their artists and the album cover`() = runTest(dispatcher) {
        provider.searchPageAnswer = { kind, offset, _ ->
            assertEquals(CatalogKind.Song, kind)
            AppResult.Success(
                CatalogPage(
                    songs = if (offset > 0) {
                        emptyList()
                    } else {
                        listOf(
                            SongDto(
                                id = "t1",
                                title = "Low Tide",
                                albumId = "al1",
                                displayArtist = "Zinc Owls",
                                artists = listOf(ArtistRefDto("ar1", "Zinc Owls")),
                                duration = 90,
                                coverArt = "c-t1"
                            )
                        )
                    }
                )
            )
        }

        val items = loaded(repository(), LibraryTab.Tracks)

        val track = (items.single() as LibraryTrackItem).track
        assertEquals("Low Tide", track.title)
        assertEquals(listOf(ArtistLink("ar1", ArtistRole.ARTIST)), track.artists)
        assertEquals("Zinc Owls", track.displayArtist)
        assertTrue(track.showArtists)
        assertEquals(90_000L, track.durationMs)
        assertEquals(CoverArt("s", "c-t1"), track.cover)
        assertEquals("al1", track.albumId)
        assertEquals(null, track.number)
    }

    @Test
    fun `artists and playlists come in one call each`() = runTest(dispatcher) {
        provider.artistsResult.succeed(
            listOf(
                ArtistDto(id = "ar2", name = "Birch", albumCount = 3, coverArt = "c-ar2"),
                ArtistDto(id = "ar1", name = "Amber")
            )
        )
        provider.playlistsResult =
            AppResult.Success(listOf(PlaylistDto(id = "p1", name = "Night", owner = "someone", songCount = 4)))
        val repository = repository()

        val artists = loaded(repository, LibraryTab.Artists)
        val playlists = loaded(repository, LibraryTab.Playlists)

        assertEquals(
            listOf(
                ArtistItem("ar1", "Amber", 0, null, favorite = false),
                ArtistItem("ar2", "Birch", 3, CoverArt("s", "c-ar2"), favorite = false)
            ),
            artists
        )
        assertEquals(listOf(PlaylistItem("p1", "Night", "someone", 4, null)), playlists)
        assertEquals(1, provider.callLog.count { it.first() == "artists" })
        assertEquals(1, provider.playlistsCalls)
    }

    @Test
    fun `a pending unstar hides the album from the favorites at once`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.Starred] = AppResult.Success(
            listOf(
                album("al1", "Amber", starred = "2025-01-01T00:00:00Z"),
                album("al2", "Birch", starred = "2025-01-01T00:00:00Z")
            )
        )
        val repository = repository()
        val favorites = LibraryFilters(favoritesOnly = true)
        assertEquals(2, loaded(repository, LibraryTab.Albums, filters = favorites).size)

        database.outboxDao().toggle("s", StarKind.ALBUM, "al1", now = NOW)

        assertEquals(
            listOf("al2"),
            repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, favorites).asSnapshot().map {
                it.id
            }
        )
    }

    @Test
    fun `a star given since the favorites were fetched shows at once, without a call`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.Starred] =
            AppResult.Success(listOf(album("al1", "Amber", starred = "2025-01-01T00:00:00Z")))
        database.catalogDao().upsertAlbums(listOf(cachedAlbum("x1", "Birch")))
        val repository = repository()
        val favorites = LibraryFilters(favoritesOnly = true)
        assertEquals(listOf("al1"), loaded(repository, LibraryTab.Albums, filters = favorites).map { it.id })
        val calls = provider.albumListRequests.size

        database.outboxDao().toggle("s", StarKind.ALBUM, "x1", now = NOW)

        assertEquals(
            listOf("al1", "x1"),
            repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, favorites).asSnapshot().map { it.id }
        )
        assertEquals(calls, provider.albumListRequests.size)
    }

    @Test
    fun `a complete favorites answer unstars what the server no longer stars`() = runTest(dispatcher) {
        database.catalogDao().upsertAlbums(listOf(cachedAlbum("x1", "Birch").copy(starredAt = 5)))
        provider.albumLists[AlbumListQuery.Starred] =
            AppResult.Success(listOf(album("al1", "Amber", starred = "2025-01-01T00:00:00Z")))
        val repository = repository()

        val items = loaded(repository, LibraryTab.Albums, filters = LibraryFilters(favoritesOnly = true))

        assertEquals(listOf("al1"), items.map { it.id })
        assertEquals(null, database.catalogDao().getAlbums("s").single { it.id == "x1" }.starredAt)
    }

    @Test
    fun `an incomplete source shows in the server's order, without the sort yet`() = runTest(dispatcher) {
        val first = (0 until 50).map { song("t%02d".format(it), "Title %02d".format(49 - it)) }
        provider.searchPageAnswer = { _, offset, _ ->
            if (offset ==
                0
            ) {
                AppResult.Success(CatalogPage(songs = first))
            } else {
                AppResult.Failure(DomainError.Unreachable)
            }
        }
        val repository = repository()

        // A list whose next page failed cannot be read with `asSnapshot`: wait for the failure, then read the rows
        // in the order the list shows them while the source is incomplete.
        val collecting = backgroundScope.launch {
            repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
        }
        reachability.unreachable.first { it }
        collecting.cancel()
        val plan = LibrarySources.plan(LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None, currentYear = 2026)
        val query = LibraryQueryBuilder.rows(
            "s",
            LibraryTab.Tracks,
            LibrarySort.AToZ,
            LibraryFilters.None,
            plan.sourceFor(false)
        )
        val items = Pager(PagingConfig(pageSize = 50)) { database.libraryDao().tracks(query) }.flow.asSnapshot()

        assertEquals(first.map { it.id }, items.map { it.id })
        val state = repository.observeListState("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).first()
        assertEquals(
            LibraryListState(
                LibraryMode.Remote,
                complete = false,
                sortApplied = false,
                count = 50,
                failure = DomainError.Unreachable
            ),
            state
        )
    }

    @Test
    fun `a background load that fails keeps its error in the list state until a resume loads the rest`() =
        runTest(dispatcher) {
            val all = (0 until 120).map { song("t%03d".format(it), "Title %03d".format(119 - it)) }
            var failing = true
            provider.searchPageAnswer = { _, offset, size ->
                if (offset > 0 && failing) {
                    AppResult.Failure(DomainError.ServerError(0))
                } else {
                    AppResult.Success(CatalogPage(songs = all.drop(offset).take(size)))
                }
            }
            val repository = repository()
            val collecting = backgroundScope.launch {
                repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
            }
            val states = repository.observeListState("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)

            val failed = states.first { it.failure != null }
            assertEquals(DomainError.ServerError(0), failed.failure)
            assertFalse(failed.complete)
            val calls = provider.callLog.count { it.first() == "searchPage" }
            advanceUntilIdle()
            // Stopped: nothing is asked again by itself while the connection does not change.
            assertEquals(calls, provider.callLog.count { it.first() == "searchPage" })

            failing = false
            repository.resume("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)
            val done = states.first { it.complete }
            collecting.cancel()

            assertNull(done.failure)
            assertEquals(120, done.count)
        }

    @Test
    fun `after a failed first load nothing is asked until the connection comes back, then the whole list loads`() =
        runTest(dispatcher) {
            val all = (0 until 120).map { song("t%03d".format(it), "Title %03d".format(119 - it)) }
            var failing = true
            provider.searchPageAnswer = { _, offset, size ->
                if (failing) {
                    AppResult.Failure(DomainError.ServerError(0))
                } else {
                    AppResult.Success(CatalogPage(songs = all.drop(offset).take(size)))
                }
            }
            val repository = repository()
            val collecting = backgroundScope.launch {
                repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
            }
            val states = repository.observeListState("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)

            assertEquals(DomainError.ServerError(0), states.first { it.failure != null }.failure)
            advanceUntilIdle()
            val calls = provider.callLog.count { it.first() == "searchPage" }
            advanceUntilIdle()
            assertEquals(calls, provider.callLog.count { it.first() == "searchPage" })

            failing = false
            connectivity.setOnline(false)
            // Nothing was fetched: offline the list reads the cache, and nothing is asked.
            states.first { it.mode == LibraryMode.Cache }
            assertEquals(calls, provider.callLog.count { it.first() == "searchPage" })
            connectivity.setOnline(true)
            val done = states.first { it.complete }
            collecting.cancel()

            assertNull(done.failure)
            assertEquals(120, done.count)
            // The first part is fetched again from its start before the rest.
            assertEquals(0, provider.callLog.filter { it.first() == "searchPage" }.drop(calls).first()[2])
        }

    @Test
    fun `a resume after a failed first load refreshes a stale first part before the rest`() = runTest(dispatcher) {
        val all = (0 until 120).map { song("t%03d".format(it), "Title %03d".format(119 - it)) }
        var failHead = false
        var failRest = true
        provider.searchPageAnswer = { _, offset, size ->
            val fails = if (offset == 0) failHead else failRest
            if (fails) {
                AppResult.Failure(DomainError.ServerError(0))
            } else {
                AppResult.Success(CatalogPage(songs = all.drop(offset).take(size)))
            }
        }
        val repository = repository()
        val states = repository.observeListState("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)
        // A first visit loads the first part, then stops on the second.
        var collecting = backgroundScope.launch {
            repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
        }
        states.first { it.failure != null }
        collecting.cancel()

        // Later, the first part is stale and the server fails on it.
        clock.advanceBy(PageRefresher.MAX_AGE_MILLIS + 1)
        failHead = true
        collecting = backgroundScope.launch {
            repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
        }
        states.first { it.failure != null && it.count == 50 }
        advanceUntilIdle()
        val calls = provider.callLog.count { it.first() == "searchPage" }

        failHead = false
        failRest = false
        repository.resume("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)
        val done = states.first { it.complete }
        collecting.cancel()

        assertNull(done.failure)
        assertEquals(0, provider.callLog.filter { it.first() == "searchPage" }.drop(calls).first()[2])
    }

    @Test
    fun `a refresh that works, as a pull does, clears the failure and loads the rest`() = runTest(dispatcher) {
        val all = (0 until 120).map { song("t%03d".format(it), "Title %03d".format(119 - it)) }
        var failing = true
        provider.searchPageAnswer = { _, offset, size ->
            if (offset > 0 && failing) {
                AppResult.Failure(DomainError.ServerError(0))
            } else {
                AppResult.Success(CatalogPage(songs = all.drop(offset).take(size)))
            }
        }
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
        val flusher = OutboxFlusher(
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
        val background = BackgroundLoads(
            ConnectivityStatus(connectivity, reachability),
            connectivity,
            database.pageDao(),
            clock
        )
        val plan = LibrarySources.plan(LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None, currentYear = 2026)
        val key = listKey("s", plan)
        val list = background.listLoader(
            "s",
            key,
            plan.parts,
            LibraryPageLoader(database.libraryDao(), provider, refresher, flusher, clock)
        )
        val loading = backgroundScope.launch { background.loadToTheEnd(list, key, 50) }

        assertEquals(DomainError.ServerError(0), background.failure(key).first { it != null })
        failing = false
        assertTrue(list.refresh(50) is AppResult.Success)

        assertNull(background.failure(key).first { it == null })
        database.libraryDao().observeComplete("s", plan.keys).first { it }
        loading.cancel()
        assertEquals(120, database.pageDao().entryIds("s", plan.keys.first()).size)
    }

    @Test
    fun `a source loads to its end in the background, then the sort applies`() = runTest(dispatcher) {
        val all = (0 until 230).map { song("t%03d".format(it), "Title %03d".format(229 - it)) }
        provider.searchPageAnswer =
            { _, offset, size -> AppResult.Success(CatalogPage(songs = all.drop(offset).take(size))) }
        val repository = repository()

        // No scrolling, and more rows than the first read of the paging source: the list goes on loading by itself.
        val collecting = backgroundScope.launch {
            repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).collect {}
        }
        val state = repository.observeListState("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None)
            .first { it.complete }
        collecting.cancel()

        assertEquals(LibraryListState(LibraryMode.Remote, complete = true, sortApplied = true, count = 230), state)
        assertEquals(listOf(0, 50, 100, 150, 200), provider.callLog.filter { it.first() == "searchPage" }.map { it[2] })
        val items = repository.pages("s", LibraryTab.Tracks, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()
        // The snapshot holds the first read of the paging source: the start of the sorted list.
        assertEquals(all.reversed().take(items.size).map { it.id }, items.map { it.id })
        assertTrue(items.size >= 50)
    }

    @Test
    fun `the unfiltered albums keep the server's sort and do not load ahead`() = runTest(dispatcher) {
        provider.albumListAnswer = { _, size, offset ->
            AppResult.Success((offset until offset + size).map { album("al%03d".format(it), "Album %03d".format(it)) })
        }
        val repository = repository()

        val items = repository.pages(
            "s",
            LibraryTab.Albums,
            LibrarySort.RecentlyAdded,
            LibraryFilters.None
        ).asSnapshot()

        assertEquals("al000", items.first().id)
        val state = repository.observeListState("s", LibraryTab.Albums, LibrarySort.RecentlyAdded, LibraryFilters.None)
            .first()
        assertFalse(state.complete)
        assertTrue(state.sortApplied)
        assertTrue(provider.albumListRequests.size < 10)
    }

    @Test
    fun `a collected list that never reached its end loads again from the server after the cache is cleared`() =
        runTest(dispatcher) {
            var prefix = "a"
            // The server never ends, so the list stays incomplete before and after the clear.
            provider.albumListAnswer = { _, size, offset ->
                AppResult.Success((offset until offset + size).map { album("$prefix%03d".format(it), "Album $it") })
            }
            val repository = repository()

            repository.pages("s", LibraryTab.Albums, LibrarySort.RecentlyAdded, LibraryFilters.None).test {
                // One collection from the start: its loader ran the first load itself and stays for the whole test.
                // After the clear the emptied generation triggers an APPEND, and loadNext fetches from offset 0
                // (no stamp left).
                assertEquals("a000", awaitFirstItem())
                val requests = provider.albumListRequests.size
                database.storageDao().clearCatalog("s")
                prefix = "b"

                assertEquals("b000", awaitFirstItem())
                assertTrue(provider.albumListRequests.size > requests)
                cancelAndIgnoreRemainingEvents()
            }
        }

    /**
     * The first id of the next list that has one. A generation the paging source's invalidation replaces can stall
     * while it is read, so a read that stalls is skipped.
     */
    private suspend fun ReceiveTurbine<PagingData<LibraryItem>>.awaitFirstItem(): String {
        while (true) {
            val first = withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) { flowOf(awaitItem()).asSnapshot().firstOrNull() }
            if (first != null) return first.id
        }
    }

    @Test
    fun `a list is stale when never fetched or fetched over 15 minutes ago, and only online`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(listOf(album("al1", "Birch")))
        val repository = repository()
        assertTrue(repository.isStale("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None))

        repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()
        assertFalse(repository.isStale("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None))

        clock.advanceBy(PageRefresher.MAX_AGE_MILLIS)
        assertFalse(repository.isStale("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None))
        clock.advanceBy(1)
        assertTrue(repository.isStale("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None))

        connectivity.setOnline(false)
        assertFalse(repository.isStale("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None))
    }

    @Test
    fun `the genres are fetched once in 15 minutes and listed by album count`() = runTest(dispatcher) {
        provider.genresResult.succeed(
            listOf(GenreDto("Rock", 30, 3), GenreDto("Jazz", 10, 9), GenreDto("", 1, 1))
        )
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.refreshGenres("s", force = false))
        assertEquals(AppResult.Success(Unit), repository.refreshGenres("s", force = false))

        assertEquals(listOf(Genre("Jazz", 9), Genre("Rock", 3)), repository.observeGenres("s").first())
        assertEquals(1, provider.callLog.count { it.first() == "genres" })
        assertEquals(NOW, database.pageDao().fetch("s", PageKey.GENRES)?.fetchedAt)
    }

    @Test
    fun `the library is empty once the server answered no album`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(emptyList())
        val repository = repository()

        repository.observeIsEmptyLibrary("s").test {
            assertFalse(awaitItem())
            repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an empty filtered list keeps the library known as not empty`() = runTest(dispatcher) {
        provider.albumLists[AlbumListQuery.AlphabeticalByName] = AppResult.Success(listOf(album("al1", "Birch")))
        provider.albumLists[AlbumListQuery.Starred] = AppResult.Success(emptyList())
        val repository = repository()
        repository.pages("s", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None).asSnapshot()

        val filtered = loaded(repository, LibraryTab.Albums, filters = LibraryFilters(favoritesOnly = true))

        assertEquals(emptyList<Any>(), filtered)
        assertFalse(repository.observeIsEmptyLibrary("s").first())
    }

    @Test
    fun `an unsupported sort falls back to A to Z`() = runTest(dispatcher) {
        provider.artistsResult.succeed(
            listOf(ArtistDto(id = "ar2", name = "Birch"), ArtistDto(id = "ar1", name = "Amber"))
        )

        val artists = loaded(repository(), LibraryTab.Artists, LibrarySort.Year)

        assertEquals(listOf("ar1", "ar2"), artists.map { it.id })
    }

    private companion object {
        const val NOW = 10_000_000L
        const val SNAPSHOT_TIMEOUT_MS = 2_000L
    }
}
