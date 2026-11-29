package party.maigo.music.core.data.library

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingConfig
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.room.Room
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.dao.LibraryAlbumRow
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalPagingApi::class)
@RunWith(RobolectricTestRunner::class)
class LibraryRemoteMediatorTest {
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

    private val state = PagingState<Int, LibraryAlbumRow>(emptyList(), null, PagingConfig(PAGE), 0)

    /** The server's alphabetical list: `al000` to `al119`. */
    private val catalog = (0 until 120).map { AlbumDto(id = "al%03d".format(it), name = "Album $it") }

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        provider.albumListAnswer = { query, size, offset ->
            if (query == AlbumListQuery.AlphabeticalByName) {
                AppResult.Success(catalog.drop(offset).take(size))
            } else {
                null
            }
        }
    }

    @After
    fun tearDown() = database.close()

    private fun TestScope.mediator(
        tab: LibraryTab = LibraryTab.Albums,
        filters: LibraryFilters = LibraryFilters.None,
        flusher: OutboxFlusher = flusher()
    ): LibraryRemoteMediator<LibraryAlbumRow> = LibraryRemoteMediator(listLoader(tab, filters, flusher))

    private fun TestScope.listLoader(
        tab: LibraryTab = LibraryTab.Albums,
        filters: LibraryFilters = LibraryFilters.None,
        flusher: OutboxFlusher = flusher()
    ): LibraryListLoader {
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
        val loader = LibraryPageLoader(database.libraryDao(), provider, refresher, flusher, clock)
        val plan = LibrarySources.plan(tab, LibrarySort.AToZ, filters, currentYear = 2026)
        return LibraryListLoader("s", plan.parts, loader, database.pageDao(), connectivity, clock)
    }

    private fun TestScope.flusher() = OutboxFlusher(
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

    private val key = "library:albums:alphabetical"

    private suspend fun ids(k: String = key) = database.pageDao().entryIds("s", k)

    private fun RemoteMediator.MediatorResult.error(): DomainError =
        ((this as RemoteMediator.MediatorResult.Error).throwable as LibraryLoadException).error

    private fun RemoteMediator.MediatorResult.ended(): Boolean =
        (this as RemoteMediator.MediatorResult.Success).endOfPaginationReached

    @Test
    fun `a page fetched less than 15 minutes ago is not loaded again`() = runTest(dispatcher) {
        val mediator = mediator()
        assertEquals(RemoteMediator.InitializeAction.LAUNCH_INITIAL_REFRESH, mediator.initialize())
        mediator.load(LoadType.REFRESH, state)

        clock.advanceBy(15 * 60_000L)
        assertEquals(RemoteMediator.InitializeAction.SKIP_INITIAL_REFRESH, mediator.initialize())
        clock.advanceBy(1)
        assertEquals(RemoteMediator.InitializeAction.LAUNCH_INITIAL_REFRESH, mediator.initialize())
        assertEquals(1, provider.albumListRequests.size)
    }

    @Test
    fun `a refresh replaces the entries of the key from the first page`() = runTest(dispatcher) {
        database.pageDao().replaceEntries("s", key, listOf("old1", "old2"), 1, 2, true)
        val mediator = mediator()

        val result = mediator.load(LoadType.REFRESH, state)

        assertFalse(result.ended())
        assertEquals(catalog.take(PAGE).map { it.id }, ids())
        assertEquals(
            listOf(Triple<AlbumListQuery, Int, Int>(AlbumListQuery.AlphabeticalByName, PAGE, 0)),
            provider.albumListRequests
        )
        val fetch = database.pageDao().fetch("s", key)
        assertEquals(NOW, fetch?.fetchedAt)
        assertEquals(PAGE, fetch?.nextOffset)
        assertEquals(false, fetch?.endReached)
    }

    @Test
    fun `an append goes on from the next offset until the server has no more`() = runTest(dispatcher) {
        val mediator = mediator()
        mediator.load(LoadType.REFRESH, state)

        assertFalse(mediator.load(LoadType.APPEND, state).ended())
        assertTrue(mediator.load(LoadType.APPEND, state).ended())
        assertTrue(mediator.load(LoadType.APPEND, state).ended())

        assertEquals(catalog.map { it.id }, ids())
        assertEquals(listOf(0, 50, 100), provider.albumListRequests.map { it.third })
        assertEquals(true, database.pageDao().fetch("s", key)?.endReached)
    }

    @Test
    fun `an item the server repeats where two pages meet is listed once`() = runTest(dispatcher) {
        val shifted = listOf(catalog[49]) + catalog.subList(50, 99)
        provider.albumListAnswer = { _, size, offset ->
            AppResult.Success(if (offset == 0) catalog.take(size) else shifted.take(size))
        }
        val mediator = mediator()
        mediator.load(LoadType.REFRESH, state)

        mediator.load(LoadType.APPEND, state)

        val stored = ids()
        assertEquals(stored.distinct(), stored)
        assertEquals(catalog.take(99).map { it.id }, stored)
        assertEquals(PAGE * 2, database.pageDao().fetch("s", key)?.nextOffset)
    }

    @Test
    fun `offline, nothing is asked and the loads fail as offline so a retry can go on`() = runTest(dispatcher) {
        connectivity.setOnline(false)
        val mediator = mediator()

        assertEquals(RemoteMediator.InitializeAction.SKIP_INITIAL_REFRESH, mediator.initialize())
        assertEquals(DomainError.NetworkUnavailable, mediator.load(LoadType.REFRESH, state).error())
        assertEquals(DomainError.NetworkUnavailable, mediator.load(LoadType.APPEND, state).error())
        assertTrue(mediator.load(LoadType.PREPEND, state).ended())

        assertEquals(emptyList<Triple<AlbumListQuery, Int, Int>>(), provider.albumListRequests)
        assertEquals(0, servers.credentialReads)
    }

    @Test
    fun `a retry once back online goes on from where the list stopped, keeping what was loaded`() =
        runTest(dispatcher) {
            val mediator = mediator()
            mediator.load(LoadType.REFRESH, state)
            mediator.load(LoadType.APPEND, state)
            connectivity.setOnline(false)
            assertEquals(DomainError.NetworkUnavailable, mediator.load(LoadType.APPEND, state).error())

            connectivity.setOnline(true)
            assertTrue(mediator.load(LoadType.APPEND, state).ended())

            assertEquals(catalog.map { it.id }, ids())
            assertEquals(listOf(0, 50, 100), provider.albumListRequests.map { it.third })
        }

    @Test
    fun `a server error is an error result and keeps the cache`() = runTest(dispatcher) {
        database.pageDao().replaceEntries("s", key, listOf("old1"), 1, 1, false)
        provider.albumListAnswer = { _, _, _ -> AppResult.Failure(DomainError.ServerError(500)) }

        val result = mediator().load(LoadType.REFRESH, state)

        val error = (result as RemoteMediator.MediatorResult.Error).throwable
        assertEquals(DomainError.ServerError(500), (error as LibraryLoadException).error)
        assertEquals(listOf("old1"), ids())
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a first load the background loading ran and failed fails the pager's refresh too`() = runTest(dispatcher) {
        provider.albumListAnswer = { _, _, _ -> AppResult.Failure(DomainError.ServerError(500)) }
        val list = listLoader()
        val mediator = LibraryRemoteMediator<LibraryAlbumRow>(list)
        assertEquals(RemoteMediator.InitializeAction.LAUNCH_INITIAL_REFRESH, mediator.initialize())

        assertEquals(AppResult.Failure(DomainError.ServerError(500)), list.firstLoad(50))

        assertEquals(DomainError.ServerError(500), mediator.load(LoadType.REFRESH, state).error())
        assertEquals(1, provider.albumListRequests.size)
    }

    @Test
    fun `a server that does not answer is reported unreachable`() = runTest(dispatcher) {
        provider.albumListAnswer = { _, _, _ -> AppResult.Failure(DomainError.Unreachable) }

        val result = mediator().load(LoadType.APPEND, state)

        assertEquals(
            DomainError.Unreachable,
            ((result as RemoteMediator.MediatorResult.Error).throwable as LibraryLoadException).error
        )
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `rejected credentials sign the server out once`() = runTest(dispatcher) {
        provider.albumListAnswer = { _, _, _ -> AppResult.Failure(DomainError.Unauthorized) }
        val mediator = mediator()

        val first = mediator.load(LoadType.REFRESH, state)
        val second = mediator.load(LoadType.APPEND, state)

        assertEquals(
            DomainError.Unauthorized,
            ((first as RemoteMediator.MediatorResult.Error).throwable as LibraryLoadException).error
        )
        assertTrue(second is RemoteMediator.MediatorResult.Error)
        assertEquals(listOf("s"), servers.signOutCalls)
        assertEquals(1, provider.albumListRequests.size)
    }

    @Test
    fun `several genres load one after the other and a refresh starts them again`() = runTest(dispatcher) {
        provider.albumListAnswer = { query, size, offset ->
            val genre = (query as AlbumListQuery.ByGenre).genre
            val all = (0 until 60).map { AlbumDto(id = "$genre$it", name = "$genre $it") }
            AppResult.Success(all.drop(offset).take(size))
        }
        val mediator = mediator(filters = LibraryFilters(genres = setOf("Rock", "Jazz")))

        assertFalse(mediator.load(LoadType.REFRESH, state).ended())
        assertFalse(mediator.load(LoadType.APPEND, state).ended())
        assertFalse(mediator.load(LoadType.APPEND, state).ended())
        assertTrue(mediator.load(LoadType.APPEND, state).ended())

        assertEquals(
            listOf("Jazz" to 0, "Jazz" to 50, "Rock" to 0, "Rock" to 50),
            provider.albumListRequests.map { (it.first as AlbumListQuery.ByGenre).genre to it.third }
        )
        assertEquals(60, ids("library:albums:genre:Rock").size)

        mediator.load(LoadType.REFRESH, state)
        // Rock keeps its rows until it loads again.
        assertEquals(60, ids("library:albums:genre:Rock").size)
        assertFalse(mediator.load(LoadType.APPEND, state).ended())
        assertFalse(mediator.load(LoadType.APPEND, state).ended())

        assertEquals(
            listOf("Jazz" to 0, "Jazz" to 50, "Rock" to 0),
            provider.albumListRequests.drop(4).map { (it.first as AlbumListQuery.ByGenre).genre to it.third }
        )
        assertEquals(50, ids("library:albums:genre:Rock").size)
    }

    @Test
    fun `a whole list loads in one call and ends`() = runTest(dispatcher) {
        provider.artistsResult.succeed(
            listOf(ArtistDto(id = "ar1", name = "Amber Lane"), ArtistDto(id = "ar2", name = "Birch"))
        )
        val mediator = mediator(tab = LibraryTab.Artists)

        assertTrue(mediator.load(LoadType.REFRESH, state).ended())
        assertTrue(mediator.load(LoadType.APPEND, state).ended())

        assertEquals(listOf("ar1", "ar2"), ids("library:artists"))
        assertEquals(1, provider.callLog.count { it.first() == "artists" })
    }

    @Test
    fun `an answer that may predate a star the server took leaves the page stale`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val flusher = flusher()
        provider.albumListAnswer = { _, size, offset -> AppResult.Success(catalog.drop(offset).take(size)) }
        provider.albumListGate = gate
        val mediator = mediator(flusher = flusher)
        val load = async { mediator.load(LoadType.REFRESH, state) }
        runCurrent()
        assertEquals(1, provider.albumListRequests.size)
        // A star sent meanwhile: the flusher settles a line while the call is out.
        database.outboxDao().toggle("s", StarKind.ALBUM, "al000", now = NOW)
        flusher.flush()
        gate.complete(Unit)

        load.await()

        assertEquals(0L, database.pageDao().fetch("s", key)?.fetchedAt)
        assertEquals(RemoteMediator.InitializeAction.LAUNCH_INITIAL_REFRESH, mediator.initialize())
    }

    private companion object {
        const val NOW = 10_000_000L
        const val PAGE = 50
    }
}
