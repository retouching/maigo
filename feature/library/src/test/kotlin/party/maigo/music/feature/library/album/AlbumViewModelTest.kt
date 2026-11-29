package party.maigo.music.feature.library.album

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
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.library.detail.DetailContent
import party.maigo.music.feature.library.detail.DetailPageAction
import party.maigo.music.feature.library.fakes.DetailFixtures.album
import party.maigo.music.feature.library.fakes.DetailFixtures.track
import party.maigo.music.feature.library.fakes.FakeConnectivityMonitor
import party.maigo.music.feature.library.fakes.FakeDetailRepository
import party.maigo.music.feature.library.fakes.FakeItemActions
import party.maigo.music.feature.library.fakes.FakeServerRepository
import party.maigo.music.feature.library.fakes.RefreshCall

/** Robolectric: `SavedStateHandle.toRoute` decodes the route through a `Bundle`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AlbumViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private inline fun <reified T> assertInstanceOf(@Suppress("UNUSED_PARAMETER") type: Class<T>, value: Any?): T {
        assertTrue("expected ${T::class.simpleName}, got $value", value is T)
        return value as T
    }

    private val servers = FakeServerRepository()
    private val detail = FakeDetailRepository()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(connectivity, reachability)
    private val itemActions = FakeItemActions()

    private fun TestScope.viewModel(opened: Boolean = true): AlbumViewModel {
        val viewModel = AlbumViewModel(
            SavedStateHandle(mapOf("id" to "al-1")),
            servers,
            detail,
            itemActions,
            status,
            TestDispatcherProvider(main)
        )
        if (opened) viewModel.onAction(AlbumAction.Page(DetailPageAction.Opened))
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun AlbumViewModel.content() = uiState.value.page.content

    private fun AlbumViewModel.loaded(): AlbumUi =
        assertInstanceOf(DetailContent.Loaded::class.java, content()).value as AlbumUi

    private fun AlbumViewModel.page(action: DetailPageAction) = onAction(AlbumAction.Page(action))

    @Test
    fun `reads the album of the route and refreshes it on open without forcing`() = runTest(scheduler) {
        viewModel()

        assertEquals(listOf("srv" to "al-1"), detail.observed.toList())
        assertEquals(listOf(RefreshCall("srv", "al-1", force = false)), detail.calls.toList())
    }

    @Test
    fun `nothing is refreshed before the screen starts`() = runTest(scheduler) {
        val viewModel = viewModel(opened = false)
        assertTrue(detail.calls.isEmpty())

        viewModel.page(DetailPageAction.Opened)
        runCurrent()

        assertEquals(1, detail.calls.size)
    }

    @Test
    fun `shows loading while the page was never fetched and the first refresh runs`() = runTest(scheduler) {
        detail.gate = CompletableDeferred()
        val viewModel = viewModel()

        assertEquals(DetailContent.Loading, viewModel.content())
        assertFalse(viewModel.uiState.value.page.isRefreshing)
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `shows the cached album once read`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()

        assertEquals("Les Heures Bleues", viewModel.loaded().title)
        assertEquals(listOf("track-t1", "track-t2"), viewModel.loaded().rows.map { it.key })
    }

    @Test
    fun `a page never opened offline shows no connection, even when the refresh fails silently`() = runTest(scheduler) {
        connectivity.setOnline(false)
        detail.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()

        assertEquals(DetailContent.NoConnectionEmpty, viewModel.content())
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `a page never opened with a server that does not answer shows server unreachable`() = runTest(scheduler) {
        detail.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
        val viewModel = viewModel()

        assertEquals(DetailContent.ServerUnreachableEmpty, viewModel.content())
    }

    @Test
    fun `a page never opened with a server error shows loading failed, and a retry loads it`() = runTest(scheduler) {
        detail.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)), AppResult.Success(Unit))
        val viewModel = viewModel()
        assertEquals(DetailContent.LoadFailed, viewModel.content())

        detail.gate = CompletableDeferred()
        viewModel.page(DetailPageAction.Retry)
        runCurrent()
        assertEquals(DetailContent.Loading, viewModel.content())
        assertEquals(RefreshCall("srv", "al-1", force = true), detail.calls.last())

        detail.album.value = album()
        detail.gate?.complete(Unit)
        runCurrent()
        assertInstanceOf(DetailContent.Loaded::class.java, viewModel.content())
    }

    @Test
    fun `rejected credentials keep the page loading`() = runTest(scheduler) {
        detail.results = mutableListOf(AppResult.Failure(DomainError.Unauthorized))
        val viewModel = viewModel()

        assertEquals(DetailContent.Loading, viewModel.content())
    }

    @Test
    fun `a pull is forced and shows the indicator until it ends`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()
        detail.gate = CompletableDeferred()

        viewModel.page(DetailPageAction.Refresh)
        runCurrent()
        assertTrue(viewModel.uiState.value.page.isRefreshing)
        assertEquals(RefreshCall("srv", "al-1", force = true), detail.calls.last())

        detail.gate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.isRefreshing)
    }

    @Test
    fun `each start asks again and the return of the network refreshes silently`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()

        viewModel.page(DetailPageAction.Opened)
        runCurrent()
        connectivity.setOnline(false)
        runCurrent()
        connectivity.setOnline(true)
        runCurrent()

        assertEquals(List(3) { RefreshCall("srv", "al-1", force = false) }, detail.calls.toList())
    }

    @Test
    fun `a failed refresh over the cache shows the notification until it is closed`() = runTest(scheduler) {
        detail.album.value = album()
        detail.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)))
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.page.showRefreshError)
        assertInstanceOf(DetailContent.Loaded::class.java, viewModel.content())

        viewModel.page(DetailPageAction.DismissError)
        runCurrent()
        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `the notification hides while the connection is gone`() = runTest(scheduler) {
        detail.album.value = album()
        detail.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)))
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.page.showRefreshError)

        reachability.reportFailure(DomainError.Unreachable)
        runCurrent()

        assertFalse(viewModel.uiState.value.page.showRefreshError)
    }

    @Test
    fun `the header heart stars the album at once and shows it pending until the server takes it`() =
        runTest(scheduler) {
            detail.album.value = album()
            itemActions.onToggleFavorite = { detail.album.value = album(favorite = true, pending = true) }
            val viewModel = viewModel()
            assertEquals(MaigoFavoriteState.None, viewModel.loaded().favorite)

            viewModel.onAction(AlbumAction.ToggleFavorite)
            runCurrent()

            val (serverId, target) = itemActions.favorites.single()
            assertEquals("srv", serverId)
            assertEquals("al-1", assertInstanceOf(MenuTarget.Album::class.java, target).id)
            assertEquals(MaigoFavoriteState.Pending, viewModel.loaded().favorite)

            detail.album.value = album(favorite = true, pending = false)
            runCurrent()
            assertEquals(MaigoFavoriteState.Favorite, viewModel.loaded().favorite)
        }

    @Test
    fun `a pending track star shows on its row`() = runTest(scheduler) {
        detail.album.value = album(discs = listOf(Disc(1, listOf(track("t1", 1, favorite = true, pending = true)))))
        val viewModel = viewModel()

        val row = viewModel.loaded().rows.single() as AlbumRowUi.Track
        assertEquals(MaigoFavoriteState.Pending, row.favorite)
    }

    @Test
    fun `the album menu follows its star and pin and its entries act on it`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()
        val albumMenu = viewModel.loaded().menu

        viewModel.onAction(AlbumAction.OpenMenu(albumMenu))
        runCurrent()
        assertEquals(albumMenu.target, itemActions.observed.single().second)

        viewModel.onAction(AlbumAction.MenuToggleFavorite)
        runCurrent()
        viewModel.onAction(AlbumAction.MenuTogglePin)
        runCurrent()

        val target = assertInstanceOf(MenuTarget.Album::class.java, viewModel.uiState.value.menu?.target)
        assertTrue(target.favorite)
        assertTrue(target.pinned)
        assertEquals("al-1", itemActions.favorites.single().second.id)
        assertEquals("al-1", itemActions.pins.single().second.id)
        assertEquals("Mira Vale", viewModel.uiState.value.menu?.subtitle)

        viewModel.onAction(AlbumAction.CloseMenu)
        runCurrent()
        assertNull(viewModel.uiState.value.menu)
    }

    @Test
    fun `a track menu stars the track`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()
        val trackMenu = (viewModel.loaded().rows.first() as AlbumRowUi.Track).menu

        viewModel.onAction(AlbumAction.OpenMenu(trackMenu))
        runCurrent()
        viewModel.onAction(AlbumAction.MenuToggleFavorite)
        runCurrent()

        assertEquals("t1", assertInstanceOf(MenuTarget.Track::class.java, itemActions.favorites.single().second).id)
        assertTrue((viewModel.uiState.value.menu?.target as MenuTarget.Track).favorite)
    }

    @Test
    fun `a server change drops the menu and reads the album of the new server`() = runTest(scheduler) {
        detail.album.value = album()
        val viewModel = viewModel()
        viewModel.onAction(AlbumAction.OpenMenu(viewModel.loaded().menu))
        runCurrent()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertNull(viewModel.uiState.value.menu)
        assertEquals("other" to "al-1", detail.observed.last())
        assertEquals(RefreshCall("other", "al-1", force = false), detail.calls.last())
    }

    @Test
    fun `without a server the page stays loading and asks nothing`() = runTest(scheduler) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()

        viewModel.page(DetailPageAction.Refresh)
        viewModel.onAction(AlbumAction.ToggleFavorite)
        runCurrent()

        assertEquals(DetailContent.Loading, viewModel.content())
        assertTrue(detail.calls.isEmpty())
        assertTrue(itemActions.favorites.isEmpty())
    }
}
