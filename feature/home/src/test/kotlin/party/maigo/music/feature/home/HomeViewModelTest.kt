package party.maigo.music.feature.home

import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()

        private val zone = ZoneId.of("Asia/Tokyo")
        private const val SECOND = 1_000L
        private const val MINUTE = 60 * SECOND
        private const val HOUR = 60 * MINUTE

        private fun at(hour: Int, minute: Int, second: Int = 0, day: Int = 28): Long =
            LocalDateTime.of(2026, 11, day, hour, minute, second).atZone(zone).toInstant().toEpochMilli()
    }

    private val servers = FakeServerRepository()
    private val home = FakeHomeRepository()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(connectivity, reachability)
    private val clock = FakeClock(at(10, 0), zone)
    private val itemActions = FakeItemActions()

    private fun TestScope.viewModel(opened: Boolean = true): HomeViewModel {
        val viewModel = HomeViewModel(
            servers,
            home,
            itemActions,
            status,
            clock,
            TestDispatcherProvider(dispatcher.dispatcher)
        )
        if (opened) viewModel.onAction(HomeAction.Opened)
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun card(id: String, cover: String? = "cv-$id") =
        AlbumCard(id, "Album $id", "Artist $id", cover?.let { CoverArt("srv", it) })

    private fun filled(
        tiles: List<HomeTile> = listOf(HomeTile.Favorites),
        recent: List<AlbumCard> = listOf(card("r1")),
        frequent: List<AlbumCard> = emptyList(),
        newest: List<AlbumCard> = listOf(card("n1"))
    ) = HomeContent(
        tiles = tiles,
        categoryTiles = emptyList(),
        quickPicks = emptyList(),
        recent = recent,
        latestFromTopArtists = frequent,
        newest = newest,
        random = emptyList(),
        artists = emptyList(),
        genreRows = emptyList(),
        isEmptyCache = false
    )

    private fun HomeViewModel.loaded() = assertInstanceOf(HomeUiContent.Loaded::class.java, uiState.value.content)

    @Test
    fun `shows loading while the cache is empty and the first refresh runs`() = runTest(dispatcher.scheduler) {
        home.gate = CompletableDeferred()
        val viewModel = viewModel()

        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `refreshes the current server on open without forcing`() = runTest(dispatcher.scheduler) {
        viewModel()

        assertEquals(listOf(RefreshCall("srv", force = false)), home.calls.toList())
        assertEquals(listOf("srv"), home.observed.toList())
    }

    @Test
    fun `nothing is refreshed before the screen is opened`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(opened = false)
        assertTrue(home.calls.isEmpty())

        viewModel.onAction(HomeAction.Opened)
        runCurrent()

        assertEquals(listOf(RefreshCall("srv", force = false)), home.calls.toList())
    }

    @Test
    fun `opening the screen before the server is known refreshes once when it arrives`() =
        runTest(dispatcher.scheduler) {
            servers.state.value = ServerState.None
            val viewModel = viewModel()
            assertTrue(home.calls.isEmpty())

            servers.state.value = ServerState.Present(FakeServerRepository.server("srv"))
            runCurrent()

            assertEquals(listOf(RefreshCall("srv", force = false)), home.calls.toList())
            viewModel.onAction(HomeAction.DismissError)
        }

    @Test
    fun `coming back to the app refreshes again without forcing`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        assertEquals(1, home.calls.size)

        viewModel.onAction(HomeAction.Opened)
        runCurrent()

        assertEquals(
            listOf(RefreshCall("srv", force = false), RefreshCall("srv", force = false)),
            home.calls.toList()
        )
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `coming back to the app asks again while the server is unreachable`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        reachability.reportFailure(DomainError.Unreachable)
        runCurrent()

        viewModel.onAction(HomeAction.Opened)
        runCurrent()

        assertEquals(2, home.calls.size)
        assertEquals(RefreshCall("srv", force = false), home.calls.last())
    }

    @Test
    fun `a retry of the previous server does not fail the next server`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)
        val oldGate = CompletableDeferred<Unit>()
        home.gate = oldGate
        viewModel.onAction(HomeAction.Retry)
        runCurrent()
        home.gate = CompletableDeferred()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()
        oldGate.complete(Unit)
        runCurrent()

        assertEquals(listOf("srv", "srv", "other"), home.calls.map { it.serverId })
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `the indicator stays until the last of two overlapping pulls ends`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        val viewModel = viewModel()
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        home.gate = first
        viewModel.onAction(HomeAction.Refresh)
        runCurrent()
        home.gate = second
        viewModel.onAction(HomeAction.Refresh)
        runCurrent()

        first.complete(Unit)
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)

        second.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `does nothing without a server`() = runTest(dispatcher.scheduler) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()

        assertTrue(home.calls.isEmpty())
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `username comes from the credentials and stays empty when they fail`() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        assertEquals("alice", viewModel.uiState.value.username)

        val other = FakeServerRepository().apply { credentialsResult = AppResult.Failure(DomainError.StorageError) }
        val failing = HomeViewModel(
            other,
            home,
            itemActions,
            status,
            clock,
            TestDispatcherProvider(dispatcher.dispatcher)
        )
        backgroundScope.launch(dispatcher.dispatcher) { failing.uiState.collect {} }
        runCurrent()
        assertEquals("", failing.uiState.value.username)
    }

    @Test
    fun `maps the cache to ui models with a placeholder computed by the mapper`() = runTest(dispatcher.scheduler) {
        home.content.value = filled(
            tiles = listOf(
                HomeTile.Favorites,
                HomeTile.PlaylistTile("p1", "Mix", CoverArt("srv", "pc1")),
                HomeTile.AlbumTile("a1", "Album one", null)
            ),
            recent = listOf(card("r1"), card("r2", cover = null)),
            frequent = emptyList()
        )
        val viewModel = viewModel()

        val loaded = viewModel.loaded()
        assertEquals(
            listOf("tile-favorites", "tile-playlist-p1", "tile-album-a1"),
            loaded.tileRows.flatten().map { it.key }
        )
        assertEquals(listOf(2, 1), loaded.tileRows.map { it.size })
        val playlist = loaded.tileRows[0][1] as HomeTileUi.Media
        assertEquals("Mix", playlist.title)
        assertEquals(CoverArt("srv", "pc1"), playlist.cover)
        assertEquals(coverPlaceholderFor("pc1"), playlist.placeholder)
        assertEquals(MenuTarget.Playlist("p1", "Mix", null, 0, CoverArt("srv", "pc1"), pinned = false), playlist.menu)
        val album = loaded.tileRows[1][0] as HomeTileUi.Media
        assertEquals(coverPlaceholderFor("a1"), album.placeholder)
        assertEquals(MenuTarget.Album("a1", "Album one", "", null, null, favorite = false, pinned = false), album.menu)

        assertEquals(listOf("recent-r1", "recent-r2"), loaded.recent.map { it.key })
        assertEquals("Album r1", loaded.recent[0].title)
        assertEquals("Artist r1", loaded.recent[0].subtitle)
        assertEquals(coverPlaceholderFor("cv-r1"), loaded.recent[0].placeholder)
        assertEquals(coverPlaceholderFor("r2"), loaded.recent[1].placeholder)
        assertTrue(loaded.frequent.isEmpty())
        assertEquals(listOf("newest-n1"), loaded.newest.map { it.key })
    }

    @Test
    fun `shows the empty library after a successful refresh that found nothing`() = runTest(dispatcher.scheduler) {
        home.onRefreshed = {
            home.content.value = filled(emptyList(), emptyList(), emptyList(), emptyList())
        }
        val viewModel = viewModel()

        assertEquals(HomeUiContent.EmptyLibrary, viewModel.uiState.value.content)
        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `shows no connection empty when the cache is empty and the refresh failed offline`() =
        runTest(dispatcher.scheduler) {
            connectivity.setOnline(false)
            home.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
            val viewModel = viewModel()

            assertEquals(HomeUiContent.NoConnectionEmpty, viewModel.uiState.value.content)
            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `shows server unreachable empty when the cache is empty and the server cannot be reached`() =
        runTest(dispatcher.scheduler) {
            home.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
            val viewModel = viewModel()

            assertEquals(HomeUiContent.ServerUnreachableEmpty, viewModel.uiState.value.content)
            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `shows server unreachable empty when the cache is empty and the server does not answer in time`() =
        runTest(dispatcher.scheduler) {
            home.results = mutableListOf(AppResult.Failure(DomainError.Timeout))
            val viewModel = viewModel()

            assertEquals(HomeUiContent.ServerUnreachableEmpty, viewModel.uiState.value.content)
        }

    @Test
    fun `no connection wins over a server that cannot be reached on an empty cache`() = runTest(dispatcher.scheduler) {
        connectivity.setOnline(false)
        home.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
        val viewModel = viewModel()

        assertEquals(HomeUiContent.NoConnectionEmpty, viewModel.uiState.value.content)
    }

    @Test
    fun `an error that is not the network shows load failed, not offline empty`() = runTest(dispatcher.scheduler) {
        listOf(DomainError.NotFound, DomainError.ServerError(500)).forEach { error ->
            home.results = mutableListOf(AppResult.Failure(error))
            val viewModel = viewModel()

            assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content, "$error")
            assertFalse(viewModel.uiState.value.showRefreshError)
        }
    }

    @Test
    fun `retry from load failed forces a refresh and recovers`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        home.results = mutableListOf(AppResult.Success(Unit))
        home.onRefreshed = { home.content.value = filled() }

        viewModel.onAction(HomeAction.Retry)
        runCurrent()

        assertEquals(RefreshCall("srv", force = true), home.calls.last())
        viewModel.loaded()
    }

    @Test
    fun `a failure of the previous server does not survive a server change`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)
        home.gate = CompletableDeferred()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertEquals(RefreshCall("other", force = false), home.calls.last())
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `retry from offline empty forces a refresh, shows loading, then the content`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()
        assertEquals(HomeUiContent.NoConnectionEmpty, viewModel.uiState.value.content)
        home.results = mutableListOf(AppResult.Success(Unit))
        home.onRefreshed = { home.content.value = filled() }
        home.gate = CompletableDeferred()

        viewModel.onAction(HomeAction.Retry)
        runCurrent()

        assertEquals(RefreshCall("srv", force = true), home.calls.last())
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
        assertFalse(viewModel.uiState.value.isRefreshing)

        home.gate?.complete(Unit)
        runCurrent()
        viewModel.loaded()
    }

    @Test
    fun `pull to refresh forces the refresh and shows the indicator until it ends`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.isRefreshing)
        home.gate = CompletableDeferred()

        viewModel.onAction(HomeAction.Refresh)
        runCurrent()

        assertEquals(RefreshCall("srv", force = true), home.calls.last())
        assertTrue(viewModel.uiState.value.isRefreshing)
        viewModel.loaded()

        home.gate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `the silent refresh on open does not show the pull indicator`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.gate = CompletableDeferred()
        val viewModel = viewModel()

        assertEquals(1, home.calls.size)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `a failed refresh online with a cache shows the error line`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.showRefreshError)
        viewModel.loaded()
    }

    @Test
    fun `the error line is hidden while the banner is offline and when the cache is empty`() =
        runTest(dispatcher.scheduler) {
            home.content.value = filled()
            connectivity.setOnline(false)
            home.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
            val viewModel = viewModel()
            assertFalse(viewModel.uiState.value.showRefreshError)
            viewModel.loaded()

            home.content.value = FakeHomeRepository.emptyCache()
            connectivity.setOnline(true)
            home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
            runCurrent()
            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `the error line is hidden while the server is unreachable even with a network`() =
        runTest(dispatcher.scheduler) {
            home.content.value = filled()
            home.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
            reachability.reportFailure(DomainError.Unreachable)
            val viewModel = viewModel()

            assertFalse(viewModel.uiState.value.showRefreshError)
            viewModel.loaded()
        }

    @Test
    fun `the error line hides when the server becomes unreachable and shows again when it answers`() =
        runTest(dispatcher.scheduler) {
            home.content.value = filled()
            home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
            val viewModel = viewModel()
            assertTrue(viewModel.uiState.value.showRefreshError)

            reachability.reportFailure(DomainError.Unreachable)
            runCurrent()
            assertFalse(viewModel.uiState.value.showRefreshError)

            reachability.reportSuccess()
            runCurrent()
            assertTrue(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `a refresh that failed while the server was unreachable never shows its error line`() =
        runTest(dispatcher.scheduler) {
            home.content.value = filled()
            home.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
            home.onRefreshed = { reachability.reportFailure(DomainError.Unreachable) }
            val viewModel = viewModel()
            reachability.reportSuccess()
            runCurrent()

            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `the error line hides when the banner goes offline`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.showRefreshError)

        connectivity.setOnline(false)
        runCurrent()

        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `the cross dismisses the error line until the next failure`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.showRefreshError)

        viewModel.onAction(HomeAction.DismissError)
        runCurrent()
        assertFalse(viewModel.uiState.value.showRefreshError)

        viewModel.onAction(HomeAction.Refresh)
        runCurrent()
        assertTrue(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `a successful refresh removes the error line`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.showRefreshError)
        home.results = mutableListOf(AppResult.Success(Unit))

        viewModel.onAction(HomeAction.Retry)
        runCurrent()

        assertFalse(viewModel.uiState.value.showRefreshError)
        assertEquals(RefreshCall("srv", force = true), home.calls.last())
    }

    @Test
    fun `refreshes without forcing when the connection comes back`() = runTest(dispatcher.scheduler) {
        connectivity.setOnline(false)
        home.content.value = filled()
        viewModel()
        assertEquals(1, home.calls.size)

        connectivity.setOnline(true)
        runCurrent()

        assertEquals(2, home.calls.size)
        assertEquals(RefreshCall("srv", force = false), home.calls.last())
    }

    @Test
    fun `no extra refresh while the connection stays up or goes down`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        viewModel()

        connectivity.setOnline(false)
        runCurrent()

        assertEquals(1, home.calls.size)
    }

    @Test
    fun `greeting follows the local hour at every boundary`() = runTest(dispatcher.scheduler) {
        val expected = listOf(
            at(4, 59) to HomeGreeting.Evening,
            at(5, 0) to HomeGreeting.Morning,
            at(11, 59) to HomeGreeting.Morning,
            at(12, 0) to HomeGreeting.Afternoon,
            at(17, 59) to HomeGreeting.Afternoon,
            at(18, 0) to HomeGreeting.Evening
        )
        expected.forEach { (moment, greeting) ->
            clock.set(moment)
            val viewModel = viewModel()
            assertEquals(greeting, viewModel.uiState.value.greeting, "at $moment")
        }
    }

    @Test
    fun `greeting uses the clock zone`() = runTest(dispatcher.scheduler) {
        clock.set(at(10, 0))
        clock.zoneId = ZoneId.of("Europe/Paris")

        assertEquals(HomeGreeting.Evening, viewModel().uiState.value.greeting)
    }

    private fun TestScope.elapse(millis: Long) {
        advanceTimeBy(millis)
        clock.advanceBy(millis)
        runCurrent()
    }

    @Test
    fun `greeting switches at 12h00, 18h00 then 5h00 while the screen is shown`() = runTest(dispatcher.scheduler) {
        clock.set(at(11, 59, 30))
        val viewModel = viewModel()
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)

        elapse(29 * SECOND)
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)
        elapse(SECOND)
        assertEquals(HomeGreeting.Afternoon, viewModel.uiState.value.greeting)

        elapse(5 * HOUR + 59 * MINUTE)
        assertEquals(HomeGreeting.Afternoon, viewModel.uiState.value.greeting)
        elapse(MINUTE)
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)

        elapse(10 * HOUR + 59 * MINUTE)
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)
        elapse(MINUTE)
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)
    }

    @Test
    fun `greeting switches at the local boundary on a daylight saving day`() = runTest(dispatcher.scheduler) {
        // Paris 2026-03-29: 2:00 jumps to 3:00, so 23:30 the evening before is 4h30 of real time before 5:00.
        val paris = ZoneId.of("Europe/Paris")
        clock.zoneId = paris
        clock.set(LocalDateTime.of(2026, 3, 28, 23, 30).atZone(paris).toInstant().toEpochMilli())
        val viewModel = viewModel()
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)

        elapse(4 * HOUR + 29 * MINUTE)
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)
        elapse(MINUTE)
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)

        // Paris 2026-10-25: 3:00 falls back to 2:00, so 23:30 on the 24th is 6h30 of real time before 5:00.
        clock.set(LocalDateTime.of(2026, 10, 24, 23, 30).atZone(paris).toInstant().toEpochMilli())
        val fall = viewModel()
        assertEquals(HomeGreeting.Evening, fall.uiState.value.greeting)

        elapse(6 * HOUR + 29 * MINUTE)
        assertEquals(HomeGreeting.Evening, fall.uiState.value.greeting)
        elapse(MINUTE)
        assertEquals(HomeGreeting.Morning, fall.uiState.value.greeting)
    }

    private val rejected = AppResult.Failure(DomainError.Unauthorized)

    @Test
    fun `rejected credentials keep the loading state on an empty cache, never load failed`() =
        runTest(dispatcher.scheduler) {
            home.results = mutableListOf(rejected)
            val viewModel = viewModel()

            assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `the home keeps its loading state while a rejected refresh signs out`() = runTest(dispatcher.scheduler) {
        home.gate = CompletableDeferred()
        home.results = mutableListOf(rejected)
        val viewModel = viewModel()
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)

        home.gate?.complete(Unit)
        runCurrent()

        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `rejected credentials with a cache show no error line`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(rejected)
        val viewModel = viewModel()

        viewModel.loaded()
        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `a rejection after a failure clears neither the screen nor the error of the failure`() =
        runTest(dispatcher.scheduler) {
            home.content.value = filled()
            home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
            val viewModel = viewModel()
            assertTrue(viewModel.uiState.value.showRefreshError)
            home.results = mutableListOf(rejected)

            viewModel.onAction(HomeAction.Refresh)
            runCurrent()

            viewModel.loaded()
            assertTrue(viewModel.uiState.value.showRefreshError)
            assertFalse(viewModel.uiState.value.isRefreshing)
        }

    @Test
    fun `the home never signs out itself, the repository does`() = runTest(dispatcher.scheduler) {
        listOf(HomeAction.Refresh, HomeAction.Retry, HomeAction.Opened).forEach { action ->
            home.results = mutableListOf(rejected)
            val viewModel = viewModel()

            viewModel.onAction(action)
            runCurrent()

            assertTrue(servers.signOutCalls.isEmpty(), "$action")
        }
    }

    @Test
    fun `a server error with an empty cache shows load failed`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()

        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)
    }

    @Test
    fun `a failed sign-out shows load failed like any other error`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.StorageError))
        val viewModel = viewModel()

        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)
    }

    @Test
    fun `a forbidden operation shows load failed, then the error line once a cache exists`() =
        runTest(dispatcher.scheduler) {
            home.results = mutableListOf(AppResult.Failure(DomainError.Forbidden))
            val viewModel = viewModel()
            assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)

            home.content.value = filled()
            viewModel.onAction(HomeAction.Retry)
            runCurrent()

            viewModel.loaded()
            assertTrue(viewModel.uiState.value.showRefreshError)
        }
}
