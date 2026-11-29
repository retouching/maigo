package party.maigo.music.feature.library.playlist

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.fakes.DetailFixtures.playlist
import party.maigo.music.feature.library.fakes.FakeConnectivityMonitor
import party.maigo.music.feature.library.fakes.FakeDetailRepository
import party.maigo.music.feature.library.fakes.FakeItemActions
import party.maigo.music.feature.library.fakes.FakeServerRepository
import party.maigo.music.feature.library.fakes.RefreshCall

/** Robolectric: `SavedStateHandle.toRoute` decodes the route through a `Bundle`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlaylistViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val servers = FakeServerRepository()
    private val detail = FakeDetailRepository()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(connectivity, reachability)
    private val itemActions = FakeItemActions()

    private fun TestScope.viewModel(opened: Boolean = true): PlaylistViewModel {
        val viewModel = PlaylistViewModel(
            SavedStateHandle(mapOf("id" to "pl-1")),
            servers,
            detail,
            itemActions,
            status,
            TestDispatcherProvider(main)
        )
        if (opened) viewModel.onAction(PlaylistAction.Page(DetailPageAction.Opened))
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun PlaylistViewModel.content() = uiState.value.page.content

    private fun PlaylistViewModel.loaded(): PlaylistUi = (content() as DetailContent.Loaded).value

    private fun PlaylistViewModel.page(action: DetailPageAction) = onAction(PlaylistAction.Page(action))

    @Test
    fun `reads the playlist of the route and refreshes it on open without forcing`() = runTest(scheduler) {
        viewModel()

        assertEquals(listOf("srv" to "pl-1"), detail.observed.toList())
        assertEquals(listOf(RefreshCall("srv", "pl-1", force = false)), detail.calls.toList())
    }

    @Test
    fun `shows loading until the first refresh gives the page`() = runTest(scheduler) {
        detail.gate = CompletableDeferred()

        assertEquals(DetailContent.Loading, viewModel().content())
    }

    @Test
    fun `shows the cached playlist once read`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        val viewModel = viewModel()

        assertEquals("Morning commute", viewModel.loaded().title)
        assertEquals(2, viewModel.loaded().rows.size)
    }

    @Test
    fun `never fetched offline shows no connection without a notification`() = runTest(scheduler) {
        connectivity.setOnline(false)
        detail.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()

        assertEquals(DetailContent.NoConnectionEmpty, viewModel.content())
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `never fetched with a server that does not answer shows unreachable`() = runTest(scheduler) {
        detail.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))

        assertEquals(DetailContent.ServerUnreachableEmpty, viewModel().content())
    }

    @Test
    fun `a pull is forced and shows the indicator until it ends`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        val viewModel = viewModel()
        detail.gate = CompletableDeferred()

        viewModel.page(DetailPageAction.Refresh)
        runCurrent()
        assertTrue(viewModel.uiState.value.page.isRefreshing)
        assertEquals(RefreshCall("srv", "pl-1", force = true), detail.calls.last())

        detail.gate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.isRefreshing)
    }

    @Test
    fun `a failed refresh over the cache shows the notification until it is closed`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        detail.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.page.showRefreshError)

        viewModel.page(DetailPageAction.DismissError)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `the playlist menu pins it and never stars it`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        val viewModel = viewModel()

        viewModel.onAction(PlaylistAction.OpenMenu(viewModel.loaded().menu))
        runCurrent()
        viewModel.onAction(PlaylistAction.MenuTogglePin)
        runCurrent()

        assertTrue((viewModel.uiState.value.menu?.target as MenuTarget.Playlist).pinned)
        assertEquals("pl-1", itemActions.pins.single().second.id)
        assertTrue(itemActions.favorites.isEmpty())

        viewModel.onAction(PlaylistAction.CloseMenu)
        runCurrent()
        assertNull(viewModel.uiState.value.menu)
    }

    @Test
    fun `a track menu stars the track`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        val viewModel = viewModel()

        viewModel.onAction(PlaylistAction.OpenMenu(viewModel.loaded().rows.first().menu))
        runCurrent()
        viewModel.onAction(PlaylistAction.MenuToggleFavorite)
        runCurrent()

        assertEquals("t1", (itemActions.favorites.single().second as MenuTarget.Track).id)
    }

    @Test
    fun `a server change drops the menu and reads the playlist of the new server`() = runTest(scheduler) {
        detail.playlist.value = playlist()
        val viewModel = viewModel()
        viewModel.onAction(PlaylistAction.OpenMenu(viewModel.loaded().menu))
        runCurrent()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertNull(viewModel.uiState.value.menu)
        assertEquals("other" to "pl-1", detail.observed.last())
    }

    @Test
    fun `without a server the page stays loading and asks nothing`() = runTest(scheduler) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()

        viewModel.onAction(PlaylistAction.MenuTogglePin)
        runCurrent()

        assertEquals(DetailContent.Loading, viewModel.content())
        assertTrue(detail.calls.isEmpty())
        assertTrue(itemActions.pins.isEmpty())
    }
}
