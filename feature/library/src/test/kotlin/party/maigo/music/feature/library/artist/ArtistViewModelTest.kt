package party.maigo.music.feature.library.artist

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
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.fakes.DetailFixtures.artist
import party.maigo.music.feature.library.fakes.FakeConnectivityMonitor
import party.maigo.music.feature.library.fakes.FakeDetailRepository
import party.maigo.music.feature.library.fakes.FakeItemActions
import party.maigo.music.feature.library.fakes.FakeServerRepository
import party.maigo.music.feature.library.fakes.RefreshCall

/** Robolectric: `SavedStateHandle.toRoute` decodes the route through a `Bundle`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ArtistViewModelTest {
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

    private fun TestScope.viewModel(opened: Boolean = true): ArtistViewModel {
        val viewModel = ArtistViewModel(
            SavedStateHandle(mapOf("id" to "ar-1")),
            servers,
            detail,
            itemActions,
            status,
            TestDispatcherProvider(main)
        )
        if (opened) viewModel.onAction(ArtistAction.Page(DetailPageAction.Opened))
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun ArtistViewModel.content() = uiState.value.page.content

    private fun ArtistViewModel.loaded(): ArtistUi = (content() as DetailContent.Loaded).value

    private fun ArtistViewModel.page(action: DetailPageAction) = onAction(ArtistAction.Page(action))

    @Test
    fun `reads the artist of the route and refreshes it on open without forcing`() = runTest(scheduler) {
        viewModel()

        assertEquals(listOf("srv" to "ar-1"), detail.observed.toList())
        assertEquals(listOf(RefreshCall("srv", "ar-1", force = false)), detail.calls.toList())
    }

    @Test
    fun `shows loading until the first refresh gives the page`() = runTest(scheduler) {
        detail.gate = CompletableDeferred()
        val viewModel = viewModel()

        assertEquals(DetailContent.Loading, viewModel.content())
    }

    @Test
    fun `shows the cached artist once read`() = runTest(scheduler) {
        detail.artist.value = artist()
        val viewModel = viewModel()

        assertEquals("Mira Vale", viewModel.loaded().name)
        assertEquals(listOf("albums-a2"), viewModel.loaded().rows.map { it.key })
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
        val viewModel = viewModel()

        assertEquals(DetailContent.ServerUnreachableEmpty, viewModel.content())
    }

    @Test
    fun `a pull is forced and shows the indicator until it ends`() = runTest(scheduler) {
        detail.artist.value = artist()
        val viewModel = viewModel()
        detail.gate = CompletableDeferred()

        viewModel.page(DetailPageAction.Refresh)
        runCurrent()
        assertTrue(viewModel.uiState.value.page.isRefreshing)
        assertEquals(RefreshCall("srv", "ar-1", force = true), detail.calls.last())

        detail.gate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.isRefreshing)
    }

    @Test
    fun `a failed refresh over the cache shows the notification until it is closed`() = runTest(scheduler) {
        detail.artist.value = artist()
        detail.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.page.showRefreshError)

        viewModel.page(DetailPageAction.DismissError)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `the header heart stars the artist and shows it pending until the server takes it`() = runTest(scheduler) {
        detail.artist.value = artist()
        itemActions.onToggleFavorite = { detail.artist.value = artist(favorite = true, pending = true) }
        val viewModel = viewModel()

        viewModel.onAction(ArtistAction.ToggleFavorite)
        runCurrent()

        val (serverId, target) = itemActions.favorites.single()
        assertEquals("srv", serverId)
        assertEquals("ar-1", (target as MenuTarget.Artist).id)
        assertEquals(MaigoFavoriteState.Pending, viewModel.loaded().favorite)
    }

    @Test
    fun `the artist menu follows its star and pin and its entries act on it`() = runTest(scheduler) {
        detail.artist.value = artist()
        val viewModel = viewModel()
        val menu = viewModel.loaded().menu

        viewModel.onAction(ArtistAction.OpenMenu(menu))
        runCurrent()
        viewModel.onAction(ArtistAction.MenuToggleFavorite)
        runCurrent()
        viewModel.onAction(ArtistAction.MenuTogglePin)
        runCurrent()

        val target = viewModel.uiState.value.menu?.target as MenuTarget.Artist
        assertTrue(target.favorite)
        assertTrue(target.pinned)
        assertEquals("ar-1", itemActions.favorites.single().second.id)
        assertEquals("ar-1", itemActions.pins.single().second.id)

        viewModel.onAction(ArtistAction.CloseMenu)
        runCurrent()
        assertNull(viewModel.uiState.value.menu)
    }

    @Test
    fun `a server change drops the menu and reads the artist of the new server`() = runTest(scheduler) {
        detail.artist.value = artist()
        val viewModel = viewModel()
        viewModel.onAction(ArtistAction.OpenMenu(viewModel.loaded().menu))
        runCurrent()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertNull(viewModel.uiState.value.menu)
        assertEquals("other" to "ar-1", detail.observed.last())
    }

    @Test
    fun `without a server the page stays loading and asks nothing`() = runTest(scheduler) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()

        viewModel.onAction(ArtistAction.ToggleFavorite)
        runCurrent()

        assertEquals(DetailContent.Loading, viewModel.content())
        assertTrue(detail.calls.isEmpty())
        assertTrue(itemActions.favorites.isEmpty())
    }
}
