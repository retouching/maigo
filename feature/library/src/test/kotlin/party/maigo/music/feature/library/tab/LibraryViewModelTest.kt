package party.maigo.music.feature.library.tab

import androidx.lifecycle.SavedStateHandle
import androidx.paging.testing.asSnapshot
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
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
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.library.LibraryListState
import party.maigo.music.core.data.library.LibraryLoadException
import party.maigo.music.core.data.library.LibraryMode
import party.maigo.music.core.data.library.LibrarySettings
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.library.fakes.FakeConnectivityMonitor
import party.maigo.music.feature.library.fakes.FakeItemActions
import party.maigo.music.feature.library.fakes.FakeLibraryPreferences
import party.maigo.music.feature.library.fakes.FakeLibraryRepository
import party.maigo.music.feature.library.fakes.FakePinsRepository
import party.maigo.music.feature.library.fakes.FakeServerRepository
import party.maigo.music.feature.library.fakes.LibraryFixtures.albumItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.pin
import party.maigo.music.feature.library.fakes.ListCall

/** Robolectric: `SavedStateHandle.toRoute` decodes the route through a `Bundle`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LibraryViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val servers = FakeServerRepository()
    private val library = FakeLibraryRepository()
    private val preferences = FakeLibraryPreferences()
    private val pins = FakePinsRepository()
    private val itemActions = FakeItemActions()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val status = ConnectivityStatus(connectivity, reachability)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): LibraryViewModel {
        val viewModel = LibraryViewModel(
            handle,
            servers,
            library,
            preferences,
            pins,
            itemActions,
            status,
            TestDispatcherProvider(main)
        )
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        backgroundScope.launch(main) { viewModel.pages.collect {} }
        runCurrent()
        return viewModel
    }

    private fun LibraryViewModel.state() = uiState.value

    private fun TestScope.act(viewModel: LibraryViewModel, action: LibraryAction) {
        viewModel.onAction(action)
        runCurrent()
    }

    @Test
    fun `opens on the albums in A-Z grid with no filter and asks the repository for that list`() = runTest(scheduler) {
        val viewModel = viewModel()

        val state = viewModel.state()
        assertEquals(LibraryTab.Albums, state.tab)
        assertEquals(LibrarySort.AToZ, state.sort)
        assertEquals(LibraryViewMode.Grid, state.viewMode)
        assertEquals(LibraryFilters.None, state.filters)
        assertEquals(
            listOf(ListCall("srv", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None)),
            library.pageCalls
        )
        assertEquals(LibrarySort.entries, state.sorts)
    }

    @Test
    fun `the sort and the album view are kept in the preferences, per tab`() = runTest(scheduler) {
        preferences.settings.value = LibrarySettings(sorts = mapOf(LibraryTab.Albums to LibrarySort.Year))
        val viewModel = viewModel()
        assertEquals(LibrarySort.Year, viewModel.state().sort)

        act(viewModel, LibraryAction.SelectSort(LibrarySort.RecentlyAdded))
        act(viewModel, LibraryAction.ToggleViewMode)

        assertEquals(LibrarySort.RecentlyAdded, preferences.settings.value.sortOf(LibraryTab.Albums))
        assertEquals(LibraryViewMode.List, preferences.settings.value.albumViewMode)
        assertEquals(LibrarySort.RecentlyAdded, viewModel.state().sort)
        assertEquals(LibraryViewMode.List, viewModel.state().viewMode)
        assertEquals(LibrarySort.RecentlyAdded, library.pageCalls.last().sort)

        act(viewModel, LibraryAction.SelectTab(LibraryTab.Artists))
        assertEquals(LibrarySort.AToZ, viewModel.state().sort)
        assertEquals(listOf(LibrarySort.AToZ), viewModel.state().sorts)
        act(viewModel, LibraryAction.SelectTab(LibraryTab.Albums))
        assertEquals(LibrarySort.RecentlyAdded, viewModel.state().sort)
    }

    @Test
    fun `filters change the list at once and Clear resets them`() = runTest(scheduler) {
        val viewModel = viewModel()

        act(viewModel, LibraryAction.SetFavoritesOnly(true))
        act(viewModel, LibraryAction.ToggleDecade(Decade.Y2010s))
        act(viewModel, LibraryAction.ToggleGenre("Jazz"))

        val filters = LibraryFilters(favoritesOnly = true, decades = setOf(Decade.Y2010s), genres = setOf("Jazz"))
        assertEquals(filters, viewModel.state().filters)
        assertEquals(3, viewModel.state().filters.activeCount)
        assertEquals(filters, library.pageCalls.last().filters)
        assertEquals(filters, library.stateCalls.last().filters)

        act(viewModel, LibraryAction.ToggleGenre("Jazz"))
        assertEquals(setOf<String>(), viewModel.state().filters.genres)

        act(viewModel, LibraryAction.ClearFilters)
        assertEquals(LibraryFilters.None, viewModel.state().filters)
        assertEquals(LibraryFilters.None, library.pageCalls.last().filters)
    }

    @Test
    fun `a tab only gets the filters it offers, and the playlists none`() = runTest(scheduler) {
        val viewModel = viewModel()
        act(viewModel, LibraryAction.ToggleDecade(Decade.Y2000s))
        act(viewModel, LibraryAction.ToggleGenre("Rock"))

        act(viewModel, LibraryAction.SelectTab(LibraryTab.Artists))
        assertEquals(LibraryFilters(genres = setOf("Rock")), viewModel.state().filters)
        assertEquals(LibraryFilters(genres = setOf("Rock")), library.pageCalls.last().filters)
        assertTrue(viewModel.state().sheet.decades.isEmpty())

        act(viewModel, LibraryAction.SelectTab(LibraryTab.Playlists))
        assertEquals(LibraryFilters.None, library.pageCalls.last().filters)
        assertFalse(viewModel.state().offersFilters)

        act(viewModel, LibraryAction.SelectTab(LibraryTab.Tracks))
        assertEquals(
            LibraryFilters(decades = setOf(Decade.Y2000s), genres = setOf("Rock")),
            library.pageCalls.last().filters
        )
    }

    @Test
    fun `the sheet offers the decades and the genres of Room, a chosen genre Room lacks first`() = runTest(scheduler) {
        library.genres.value = listOf(Genre("Rock", 12), Genre("Jazz", 4))
        val viewModel = viewModel(SavedStateHandle(mapOf("genre" to "Ambient")))

        val sheet = viewModel.state().sheet
        assertEquals(listOf("Ambient", "Rock", "Jazz"), sheet.genres.map { it.value })
        assertEquals(listOf(true, false, false), sheet.genres.map { it.selected })
        assertEquals(Decade.Choices, sheet.decades.map { it.value })
    }

    @Test
    fun `a genre from the home replaces the filters and opens the albums`() = runTest(scheduler) {
        val handle = SavedStateHandle(mapOf("genre" to "Jazz", "library_tab" to "Tracks", "library_favorites" to true))
        val viewModel = viewModel(handle)

        assertEquals(LibraryTab.Albums, viewModel.state().tab)
        assertEquals(LibraryFilters(genres = setOf("Jazz")), viewModel.state().filters)
        assertEquals(
            ListCall("srv", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters(genres = setOf("Jazz"))),
            library.pageCalls.last()
        )
    }

    @Test
    fun `the exact decade from the home is chosen and offered as one more chip`() = runTest(scheduler) {
        val viewModel = viewModel(SavedStateHandle(mapOf("decade" to Decade.Exact(1990).key)))

        assertEquals(setOf(Decade.Exact(1990)), viewModel.state().filters.decades)
        val decades = viewModel.state().sheet.decades
        assertEquals(Decade.Choices + Decade.Exact(1990), decades.map { it.value })
        assertTrue(decades.last().selected)

        act(viewModel, LibraryAction.ToggleDecade(Decade.Exact(1990)))
        assertEquals(Decade.Choices + Decade.Exact(1990), viewModel.state().sheet.decades.map { it.value })
        assertFalse(viewModel.state().sheet.decades.last().selected)
    }

    @Test
    fun `without a filter from the home the exact decade is not offered`() = runTest(scheduler) {
        val viewModel = viewModel()

        assertEquals(Decade.Choices, viewModel.state().sheet.decades.map { it.value })
    }

    @Test
    fun `the filter from the home applies once, later choices survive a new view model`() = runTest(scheduler) {
        val handle = SavedStateHandle(mapOf("genre" to "Jazz"))
        val first = viewModel(handle)
        act(first, LibraryAction.ToggleGenre("Jazz"))
        act(first, LibraryAction.SelectTab(LibraryTab.Artists))
        act(first, LibraryAction.SetFavoritesOnly(true))

        val again = viewModel(handle)

        assertEquals(LibraryTab.Artists, again.state().tab)
        assertEquals(LibraryFilters(favoritesOnly = true), again.state().filters)
    }

    @Test
    fun `the genres are refreshed on start, and forced on a pull`() = runTest(scheduler) {
        val viewModel = viewModel()

        act(viewModel, LibraryAction.Opened)
        act(viewModel, LibraryAction.Refresh)

        assertEquals(listOf("srv" to false, "srv" to true), library.genreRefreshes)
    }

    @Test
    fun `the pins become tiles with their own keys and menus`() = runTest(scheduler) {
        pins.pins.value = listOf(pin("al-9"), pin("ar-3", PinKind.Artist, subtitle = null))
        val viewModel = viewModel()

        val tiles = viewModel.state().pins
        assertEquals(listOf("pin-album-al-9", "pin-artist-ar-3"), tiles.map { it.key })
        val album = tiles[0].menu.menu.target as MenuTarget.Album
        assertTrue(album.pinned)
        assertEquals("Mira Vale", album.artist)
        assertEquals(LibraryMenuSubtitle.ArtistLabel, tiles[1].menu.subtitle)
    }

    @Test
    fun `the thin bar shows while the source loads in arrival order`() = runTest(scheduler) {
        library.listState.value =
            LibraryListState(LibraryMode.Remote, complete = false, sortApplied = false, count = 30)
        val viewModel = viewModel()
        assertTrue(viewModel.state().list.loadingBar)
        assertNull(viewModel.state().list.offlineCount)

        library.listState.value = LibraryListState(LibraryMode.Remote, complete = true, sortApplied = true, count = 80)
        runCurrent()
        assertFalse(viewModel.state().list.loadingBar)
        assertTrue(viewModel.state().list.ready)
    }

    @Test
    fun `offline the footer counts what the device kept`() = runTest(scheduler) {
        connectivity.setOnline(false)
        library.listState.value = LibraryListState(LibraryMode.Cache, complete = true, sortApplied = true, count = 4)
        val viewModel = viewModel()

        assertEquals(4, viewModel.state().list.offlineCount)

        library.listState.value = LibraryListState(LibraryMode.Remote, complete = false, sortApplied = true, count = 50)
        runCurrent()
        assertEquals(50, viewModel.state().list.offlineCount)

        library.listState.value = LibraryListState(LibraryMode.Remote, complete = true, sortApplied = true, count = 50)
        runCurrent()
        assertNull(viewModel.state().list.offlineCount)

        library.listState.value = LibraryListState(LibraryMode.Cache, complete = true, sortApplied = true, count = 0)
        runCurrent()
        assertNull(viewModel.state().list.offlineCount)
    }

    @Test
    fun `online an incomplete list has no footer`() = runTest(scheduler) {
        library.listState.value = LibraryListState(LibraryMode.Remote, complete = false, sortApplied = true, count = 50)
        val viewModel = viewModel()

        assertNull(viewModel.state().list.offlineCount)
    }

    @Test
    fun `the retry key grows when the connection or the server comes back, never while it goes away`() =
        runTest(scheduler) {
            val viewModel = viewModel()
            assertEquals(0, viewModel.state().retryKey)

            connectivity.setOnline(false)
            runCurrent()
            assertEquals(0, viewModel.state().retryKey)

            connectivity.setOnline(true)
            runCurrent()
            assertEquals(1, viewModel.state().retryKey)

            reachability.reportFailure(DomainError.Unreachable)
            runCurrent()
            assertEquals(1, viewModel.state().retryKey)

            reachability.reportSuccess()
            runCurrent()
            assertEquals(2, viewModel.state().retryKey)
        }

    @Test
    fun `a load failure online shows the notification once, until it is closed`() = runTest(scheduler) {
        val viewModel = viewModel()
        val failure = LibraryLoadException(DomainError.ServerError(0))

        act(viewModel, LibraryAction.LoadFailed(failure))
        assertTrue(viewModel.state().showRefreshError)

        act(viewModel, LibraryAction.DismissError)
        assertFalse(viewModel.state().showRefreshError)

        act(viewModel, LibraryAction.LoadFailed(failure))
        assertFalse(viewModel.state().showRefreshError)

        act(viewModel, LibraryAction.LoadFailed(LibraryLoadException(DomainError.ServerError(0))))
        assertTrue(viewModel.state().showRefreshError)

        connectivity.setOnline(false)
        runCurrent()
        assertFalse(viewModel.state().showRefreshError)
    }

    @Test
    fun `a load failure offline or with rejected credentials shows no notification`() = runTest(scheduler) {
        val viewModel = viewModel()
        act(viewModel, LibraryAction.LoadFailed(LibraryLoadException(DomainError.Unauthorized)))
        assertFalse(viewModel.state().showRefreshError)

        connectivity.setOnline(false)
        runCurrent()
        act(viewModel, LibraryAction.LoadFailed(LibraryLoadException(DomainError.NetworkUnavailable)))
        connectivity.setOnline(true)
        runCurrent()
        assertFalse(viewModel.state().showRefreshError)
    }

    @Test
    fun `the menu follows its item and its entries reach the item actions`() = runTest(scheduler) {
        val viewModel = viewModel()
        val row = albumItem("al-1").toRow()

        act(viewModel, LibraryAction.OpenMenu(row.menu))
        assertEquals(LibraryMenuSubtitle.Text("Mira Vale"), viewModel.state().menu?.subtitle)
        act(viewModel, LibraryAction.MenuTogglePin)
        act(viewModel, LibraryAction.MenuToggleFavorite)

        val target = viewModel.state().menu?.menu?.target as MenuTarget.Album
        assertTrue(target.pinned)
        assertTrue(target.favorite)
        assertEquals(listOf("srv"), itemActions.pins.map { it.first })
        assertEquals("al-1", itemActions.favorites.single().second.id)

        act(viewModel, LibraryAction.CloseMenu)
        assertNull(viewModel.state().menu)
    }

    @Test
    fun `a start after the first one asks whether the list is stale and grows the key only when it is`() =
        runTest(scheduler) {
            val viewModel = viewModel()

            act(viewModel, LibraryAction.Opened)
            assertTrue(library.staleChecks.isEmpty())
            assertEquals(0, viewModel.state().staleKey)

            act(viewModel, LibraryAction.Opened)
            assertEquals(
                listOf(ListCall("srv", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None)),
                library.staleChecks
            )
            assertEquals(0, viewModel.state().staleKey)

            library.stale = true
            act(viewModel, LibraryAction.Opened)
            assertEquals(1, viewModel.state().staleKey)
        }

    @Test
    fun `offline or with an unreachable server the bar does not slide, the footer shows offline`() =
        runTest(scheduler) {
            connectivity.setOnline(false)
            library.listState.value =
                LibraryListState(LibraryMode.Remote, complete = false, sortApplied = false, count = 30)
            val viewModel = viewModel()
            assertFalse(viewModel.state().list.loadingBar)
            assertEquals(30, viewModel.state().list.offlineCount)

            connectivity.setOnline(true)
            reachability.reportFailure(DomainError.Unreachable)
            runCurrent()
            assertFalse(viewModel.state().list.loadingBar)

            reachability.reportSuccess()
            runCurrent()
            assertTrue(viewModel.state().list.loadingBar)
        }

    @Test
    fun `a background load that stopped on an error stops the bar, shows the notification and Retry resumes it`() =
        runTest(scheduler) {
            library.listState.value =
                LibraryListState(LibraryMode.Remote, complete = false, sortApplied = false, count = 50)
            val viewModel = viewModel()
            assertTrue(viewModel.state().list.loadingBar)
            assertFalse(viewModel.state().showRefreshError)

            library.listState.value = library.listState.value.copy(failure = DomainError.ServerError(0))
            runCurrent()
            assertFalse(viewModel.state().list.loadingBar)
            assertTrue(viewModel.state().list.backgroundFailed)
            assertTrue(viewModel.state().showRefreshError)

            act(viewModel, LibraryAction.Retry)
            assertFalse(viewModel.state().showRefreshError)
            assertEquals(
                listOf(ListCall("srv", LibraryTab.Albums, LibrarySort.AToZ, LibraryFilters.None)),
                library.resumes
            )

            library.listState.value = library.listState.value.copy(failure = null)
            runCurrent()
            assertTrue(viewModel.state().list.loadingBar)
            assertFalse(viewModel.state().list.backgroundFailed)
        }

    @Test
    fun `Retry after a failed page only does not restart a healthy background loading`() = runTest(scheduler) {
        library.listState.value =
            LibraryListState(LibraryMode.Remote, complete = false, sortApplied = false, count = 50)
        val viewModel = viewModel()
        act(viewModel, LibraryAction.LoadFailed(LibraryLoadException(DomainError.ServerError(0))))
        assertTrue(viewModel.state().showRefreshError)

        act(viewModel, LibraryAction.Retry)

        assertFalse(viewModel.state().showRefreshError)
        assertTrue(library.resumes.isEmpty())
    }

    @Test
    fun `a background failure offline or with rejected credentials shows no notification`() = runTest(scheduler) {
        library.listState.value =
            LibraryListState(
                LibraryMode.Remote,
                complete = false,
                sortApplied = false,
                count = 50,
                failure = DomainError.Unauthorized
            )
        val viewModel = viewModel()
        assertFalse(viewModel.state().showRefreshError)

        connectivity.setOnline(false)
        runCurrent()
        library.listState.value = library.listState.value.copy(failure = DomainError.NetworkUnavailable)
        runCurrent()
        connectivity.setOnline(true)
        runCurrent()
        assertFalse(viewModel.state().showRefreshError)
    }

    @Test
    fun `the list state says when the source is complete`() = runTest(scheduler) {
        library.listState.value = LibraryListState(LibraryMode.Remote, complete = true, sortApplied = true, count = 0)
        val viewModel = viewModel()

        assertTrue(viewModel.state().list.complete)
    }

    @Test
    fun `the rows are mapped on the default dispatcher, off the main thread`() = runTest(scheduler) {
        library.items = listOf(albumItem("al-1"))
        val background = Executors.newSingleThreadExecutor { Thread(it, "library-default") }.asCoroutineDispatcher()
        try {
            val test: CoroutineDispatcher = main
            val dispatchers = object : DispatcherProvider {
                override val io: CoroutineDispatcher = test
                override val default: CoroutineDispatcher = background
                override val main: CoroutineDispatcher = test
                override val mainImmediate: CoroutineDispatcher = test
            }
            val viewModel = LibraryViewModel(
                SavedStateHandle(),
                servers,
                library,
                preferences,
                pins,
                itemActions,
                status,
                dispatchers
            )
            runCurrent()

            val rows = viewModel.pages.asSnapshot()

            assertEquals(listOf("album-al-1"), rows.map { it.key })
            assertTrue(library.mappingThreads.isNotEmpty())
            assertTrue(library.mappingThreads.all { it.startsWith("library-default") })
        } finally {
            background.close()
        }
    }

    @Test
    fun `an empty library is reported`() = runTest(scheduler) {
        library.emptyLibrary.value = true
        val viewModel = viewModel()

        assertTrue(viewModel.state().emptyLibrary)
    }
}
