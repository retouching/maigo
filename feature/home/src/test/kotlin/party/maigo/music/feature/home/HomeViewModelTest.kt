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

    private fun TestScope.viewModel(opened: Boolean = true): HomeViewModel {
        val viewModel = HomeViewModel(servers, home, status, clock, TestDispatcherProvider(dispatcher.dispatcher))
        if (opened) viewModel.onAction(HomeAction.Opened)
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private val events = mutableListOf<HomeEvent>()

    private fun TestScope.collectEvents(viewModel: HomeViewModel) {
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.events.collect { events += it } }
        runCurrent()
    }

    private fun card(id: String, cover: String? = "cv-$id") =
        AlbumCard(id, "Album $id", "Artist $id", cover?.let { CoverArt("srv", it) })

    private fun filled(
        tiles: List<HomeTile> = listOf(HomeTile.Favorites),
        recent: List<AlbumCard> = listOf(card("r1")),
        frequent: List<AlbumCard> = emptyList(),
        newest: List<AlbumCard> = listOf(card("n1"))
    ) = HomeContent(tiles, recent, frequent, newest, isEmptyCache = false)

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
        val album = loaded.tileRows[1][0] as HomeTileUi.Media
        assertEquals(coverPlaceholderFor("a1"), album.placeholder)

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
    fun `greeting follows the local hour at 4h59, 5h00, 17h59 and 18h00`() = runTest(dispatcher.scheduler) {
        val expected = listOf(
            at(4, 59) to HomeGreeting.Evening,
            at(5, 0) to HomeGreeting.Morning,
            at(17, 59) to HomeGreeting.Morning,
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

    @Test
    fun `greeting switches at 18h00 while the screen is shown, then at 5h00`() = runTest(dispatcher.scheduler) {
        clock.set(at(17, 59, 30))
        val viewModel = viewModel()
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)

        advanceTimeBy(29 * SECOND)
        clock.advanceBy(29 * SECOND)
        runCurrent()
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)

        advanceTimeBy(SECOND)
        clock.advanceBy(SECOND)
        runCurrent()
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)

        advanceTimeBy(10 * HOUR + 59 * MINUTE)
        clock.advanceBy(10 * HOUR + 59 * MINUTE)
        runCurrent()
        assertEquals(HomeGreeting.Evening, viewModel.uiState.value.greeting)

        advanceTimeBy(MINUTE)
        clock.advanceBy(MINUTE)
        runCurrent()
        assertEquals(HomeGreeting.Morning, viewModel.uiState.value.greeting)
    }

    private val rejected = AppResult.Failure(DomainError.Unauthorized)
    private val signedOut = HomeEvent.SignedOut("https://music.example.org", "alice")

    @Test
    fun `rejected credentials with an empty cache sign the server out and send one event`() =
        runTest(dispatcher.scheduler) {
            home.results = mutableListOf(rejected)
            val viewModel = viewModel(opened = false)
            collectEvents(viewModel)
            viewModel.onAction(HomeAction.Opened)
            runCurrent()

            assertEquals(listOf("srv"), servers.signOutCalls.toList())
            assertEquals(listOf<HomeEvent>(signedOut), events)
        }

    @Test
    fun `rejected credentials with a cache sign the server out too`() = runTest(dispatcher.scheduler) {
        home.content.value = filled()
        home.results = mutableListOf(rejected)
        val viewModel = viewModel(opened = false)
        collectEvents(viewModel)
        viewModel.onAction(HomeAction.Opened)
        runCurrent()

        assertEquals(listOf("srv"), servers.signOutCalls.toList())
        assertEquals(listOf<HomeEvent>(signedOut), events)
        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `a pull, a retry and a return to the app that get rejected sign out as well`() = runTest(dispatcher.scheduler) {
        listOf(HomeAction.Refresh, HomeAction.Retry, HomeAction.Opened).forEach { action ->
            servers.state.value = ServerState.Present(FakeServerRepository.server("srv"))
            servers.signOutCalls.clear()
            events.clear()
            home.results = mutableListOf(AppResult.Success(Unit))
            val viewModel = viewModel()
            collectEvents(viewModel)
            home.results = mutableListOf(rejected)

            viewModel.onAction(action)
            runCurrent()

            assertEquals(listOf("srv"), servers.signOutCalls.toList(), "$action")
            assertEquals(listOf<HomeEvent>(signedOut), events, "$action")
        }
    }

    @Test
    fun `the home keeps its loading state while the sign-out runs`() = runTest(dispatcher.scheduler) {
        servers.signOutGate = CompletableDeferred()
        home.results = mutableListOf(rejected)
        val viewModel = viewModel()

        assertEquals(listOf("srv"), servers.signOutCalls.toList())
        assertEquals(HomeUiContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `two refreshes rejected together sign out once`() = runTest(dispatcher.scheduler) {
        val gate = CompletableDeferred<Unit>()
        home.gate = gate
        home.results = mutableListOf(rejected)
        val viewModel = viewModel()
        collectEvents(viewModel)
        viewModel.onAction(HomeAction.Retry)
        runCurrent()
        assertEquals(2, home.calls.size)

        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("srv"), servers.signOutCalls.toList())
        assertEquals(listOf<HomeEvent>(signedOut), events)
    }

    @Test
    fun `a sign-out that fails sends no event and shows the failure like any other error`() =
        runTest(dispatcher.scheduler) {
            servers.signOutResult = AppResult.Failure(DomainError.StorageError)
            home.results = mutableListOf(rejected)
            val viewModel = viewModel()
            collectEvents(viewModel)

            assertTrue(events.isEmpty())
            assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)

            // The next rejection tries again.
            servers.signOutResult = AppResult.Success(Unit)
            viewModel.onAction(HomeAction.Retry)
            runCurrent()
            assertEquals(listOf("srv", "srv"), servers.signOutCalls.toList())
            assertEquals(listOf<HomeEvent>(signedOut), events)
        }

    @Test
    fun `unreadable credentials still sign out, with an empty address and username`() = runTest(dispatcher.scheduler) {
        servers.credentialsResult = AppResult.Failure(DomainError.StorageError)
        home.results = mutableListOf(rejected)
        val viewModel = viewModel()
        collectEvents(viewModel)
        viewModel.onAction(HomeAction.Retry)
        runCurrent()

        assertEquals(listOf<HomeEvent>(HomeEvent.SignedOut("", "")), events)
    }

    @Test
    fun `a server error with an empty cache shows load failed and signs nothing out`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.ServerError(500)))
        val viewModel = viewModel()
        collectEvents(viewModel)

        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)
        assertTrue(servers.signOutCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `the sign-out event hides the address and the username from its text`() {
        assertFalse(signedOut.toString().contains("music.example.org"))
        assertFalse(signedOut.toString().contains("alice"))
    }

    @Test
    fun `a forbidden operation never signs out, with or without a cache`() = runTest(dispatcher.scheduler) {
        home.results = mutableListOf(AppResult.Failure(DomainError.Forbidden))
        val viewModel = viewModel()
        collectEvents(viewModel)
        assertEquals(HomeUiContent.LoadFailed, viewModel.uiState.value.content)

        home.content.value = filled()
        viewModel.onAction(HomeAction.Retry)
        runCurrent()

        viewModel.loaded()
        assertTrue(viewModel.uiState.value.showRefreshError)
        assertTrue(servers.signOutCalls.isEmpty())
        assertTrue(events.isEmpty())
    }
}
