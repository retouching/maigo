package party.maigo.music.feature.favorites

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
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.favorites.FavoriteArtistRef
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.favorites.fakes.FakeConnectivityMonitor
import party.maigo.music.feature.favorites.fakes.FakeFavoritesRepository
import party.maigo.music.feature.favorites.fakes.FakeItemActions
import party.maigo.music.feature.favorites.fakes.FakeLibraryPreferences
import party.maigo.music.feature.favorites.fakes.FakeServerRepository
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.Waiting
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.album
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.artist
import party.maigo.music.feature.favorites.fakes.FavoritesFixtures.track
import party.maigo.music.feature.favorites.fakes.RefreshCall

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass")
class FavoritesViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)
    private val servers = FakeServerRepository()
    private val repository = FakeFavoritesRepository()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val itemActions = FakeItemActions()
    private val preferences = FakeLibraryPreferences()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(opened: Boolean = true): FavoritesViewModel {
        val viewModel = FavoritesViewModel(
            servers,
            repository,
            preferences,
            itemActions,
            ConnectivityStatus(connectivity, reachability),
            TestDispatcherProvider(main)
        )
        if (opened) viewModel.onAction(FavoritesAction.Opened)
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun FavoritesViewModel.content() = uiState.value.content

    private fun FavoritesViewModel.tracks() = (content() as FavoritesContent.Tracks)

    private fun TestScope.select(viewModel: FavoritesViewModel, tab: FavoritesTab) {
        viewModel.onAction(FavoritesAction.SelectTab(tab))
        runCurrent()
    }

    @Test
    fun `tracks come first, latest star first, with their count and length`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t2", "Zeta", durationMs = 120_000L), track("t1", "Alpha"))
        val viewModel = viewModel()

        assertEquals(FavoritesTab.Tracks, viewModel.uiState.value.tab)
        assertEquals(FavoritesSort.RecentlyAdded, viewModel.uiState.value.sort)
        assertEquals(listOf("track-t2", "track-t1"), viewModel.tracks().rows.map { it.key })
        assertEquals(FavoritesMetaUi(count = 2, durationMs = 345_000L), viewModel.tracks().meta)
    }

    @Test
    fun `the chips switch between tracks, albums and artists`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t1"))
        repository.albums.value = listOf(album("al1"), album("al2"))
        repository.artists.value = listOf(artist("ar1"))
        val viewModel = viewModel()

        select(viewModel, FavoritesTab.Albums)
        assertEquals(FavoritesTab.Albums, viewModel.uiState.value.tab)
        assertEquals(
            listOf("album-al1", "album-al2"),
            (viewModel.content() as FavoritesContent.Albums).rows.map {
                it.key
            }
        )
        assertEquals(2, (viewModel.content() as FavoritesContent.Albums).meta.count)

        select(viewModel, FavoritesTab.Artists)
        assertEquals(listOf("artist-ar1"), (viewModel.content() as FavoritesContent.Artists).rows.map { it.key })

        select(viewModel, FavoritesTab.Tracks)
        assertEquals(listOf("track-t1"), viewModel.tracks().rows.map { it.key })
    }

    @Test
    fun `the sort kept earlier is the one the lists are read in`() = runTest(scheduler) {
        preferences.setFavoritesSort(FavoritesSort.AToZ)
        repository.tracks.value = listOf(track("t2", "Zeta"), track("t1", "Alpha"))
        val viewModel = viewModel()

        assertEquals(FavoritesSort.AToZ, viewModel.uiState.value.sort)
        assertEquals(listOf("track-t1", "track-t2"), viewModel.tracks().rows.map { it.key })
        assertFalse(repository.observed.contains("srv" to FavoritesSort.Default))
    }

    @Test
    fun `the chosen sort is kept`() = runTest(scheduler) {
        val viewModel = viewModel()

        viewModel.onAction(FavoritesAction.SelectSort(FavoritesSort.AToZ))
        runCurrent()

        assertEquals(FavoritesSort.AToZ, preferences.settings.value.favoritesSort)
    }

    @Test
    fun `the sort reads the lists again in the other order`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t2", "Zeta"), track("t1", "Alpha"))
        val viewModel = viewModel()

        viewModel.onAction(FavoritesAction.SelectSort(FavoritesSort.AToZ))
        runCurrent()

        assertEquals(FavoritesSort.AToZ, viewModel.uiState.value.sort)
        assertEquals(listOf("track-t1", "track-t2"), viewModel.tracks().rows.map { it.key })
        assertTrue(repository.observed.contains("srv" to FavoritesSort.AToZ))
    }

    @Test
    fun `a star waiting to be sent shows at once with the pending heart, a removal is gone at once`() =
        runTest(scheduler) {
            repository.tracks.value = listOf(track("t1"), track("t2"))
            val viewModel = viewModel()
            assertEquals(
                listOf(MaigoFavoriteState.Favorite, MaigoFavoriteState.Favorite),
                viewModel.tracks().rows.map { it.favorite }
            )

            repository.tracks.value = listOf(track("t3", state = Waiting)) + repository.tracks.value.drop(1)
            runCurrent()
            assertEquals(listOf("track-t3", "track-t2"), viewModel.tracks().rows.map { it.key })
            assertEquals(MaigoFavoriteState.Pending, viewModel.tracks().rows.first().favorite)

            repository.tracks.value = repository.tracks.value.filterNot { it.id == "t2" }
            runCurrent()
            assertEquals(listOf("track-t3"), viewModel.tracks().rows.map { it.key })
        }

    @Test
    fun `an empty kind states it once a refresh ended well, and the other chips keep their rows`() =
        runTest(scheduler) {
            repository.tracks.value = listOf(track("t1"))
            val viewModel = viewModel()

            select(viewModel, FavoritesTab.Albums)

            assertEquals(FavoritesContent.Empty, viewModel.content())
            assertEquals(FavoritesTab.Albums, viewModel.uiState.value.tab)
        }

    @Test
    fun `the first refresh of an empty cache shows loading, not an empty state`() = runTest(scheduler) {
        repository.gate = CompletableDeferred()
        val viewModel = viewModel()
        assertEquals(FavoritesContent.Loading, viewModel.content())

        repository.gate?.complete(Unit)
        runCurrent()
        assertEquals(FavoritesContent.Empty, viewModel.content())
    }

    @Test
    fun `nothing cached offline shows no connection, even when the refresh fails silently`() = runTest(scheduler) {
        connectivity.setOnline(false)
        repository.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()

        assertEquals(FavoritesContent.NoConnectionEmpty, viewModel.content())
        assertFalse(viewModel.uiState.value.showRefreshError)
    }

    @Test
    fun `an empty chip offline reads no favorites once the favorites were fetched before`() = runTest(scheduler) {
        connectivity.setOnline(false)
        repository.fetched.value = true
        repository.tracks.value = listOf(track("t1"))
        repository.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()

        select(viewModel, FavoritesTab.Albums)

        assertEquals(FavoritesContent.Empty, viewModel.content())
    }

    @Test
    fun `an empty chip offline with favorites never fetched still reads no connection`() = runTest(scheduler) {
        connectivity.setOnline(false)
        repository.tracks.value = listOf(track("t1"))
        repository.results = mutableListOf(AppResult.Failure(DomainError.NetworkUnavailable))
        val viewModel = viewModel()

        select(viewModel, FavoritesTab.Albums)

        assertEquals(FavoritesContent.NoConnectionEmpty, viewModel.content())
    }

    @Test
    fun `nothing cached and a server that does not answer shows server unreachable`() = runTest(scheduler) {
        repository.results = mutableListOf(AppResult.Failure(DomainError.Unreachable))
        val viewModel = viewModel()

        assertEquals(FavoritesContent.ServerUnreachableEmpty, viewModel.content())
    }

    @Test
    fun `nothing cached and a server error shows loading failed, and a retry loads it`() = runTest(scheduler) {
        repository.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)), AppResult.Success(Unit))
        val viewModel = viewModel()
        assertEquals(FavoritesContent.LoadFailed, viewModel.content())

        repository.gate = CompletableDeferred()
        viewModel.onAction(FavoritesAction.Retry)
        runCurrent()
        assertEquals(FavoritesContent.Loading, viewModel.content())
        assertEquals(RefreshCall("srv", force = true), repository.calls.last())

        repository.tracks.value = listOf(track("t1"))
        repository.gate?.complete(Unit)
        runCurrent()
        assertTrue(viewModel.content() is FavoritesContent.Tracks)
    }

    @Test
    fun `rejected credentials keep the tab loading`() = runTest(scheduler) {
        repository.results = mutableListOf(AppResult.Failure(DomainError.Unauthorized))
        val viewModel = viewModel()

        assertEquals(FavoritesContent.Loading, viewModel.content())
    }

    @Test
    fun `each start asks when stale, and the return of the network refreshes silently`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t1"))
        val viewModel = viewModel()

        viewModel.onAction(FavoritesAction.Opened)
        runCurrent()
        connectivity.setOnline(false)
        runCurrent()
        connectivity.setOnline(true)
        runCurrent()

        assertEquals(List(3) { RefreshCall("srv", force = false) }, repository.calls.toList())
    }

    @Test
    fun `a pull is forced and shows the indicator until it ends`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t1"))
        val viewModel = viewModel()
        repository.gate = CompletableDeferred()

        viewModel.onAction(FavoritesAction.Refresh)
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)
        assertEquals(RefreshCall("srv", force = true), repository.calls.last())

        repository.gate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `a failed refresh over rows shows the notification until it is closed or the connection is gone`() =
        runTest(scheduler) {
            repository.tracks.value = listOf(track("t1"))
            repository.results = mutableListOf(AppResult.Failure(DomainError.ServerError(0)))
            val viewModel = viewModel()
            assertTrue(viewModel.uiState.value.showRefreshError)

            viewModel.onAction(FavoritesAction.DismissError)
            runCurrent()
            assertFalse(viewModel.uiState.value.showRefreshError)

            viewModel.onAction(FavoritesAction.Retry)
            runCurrent()
            assertTrue(viewModel.uiState.value.showRefreshError)
            reachability.reportFailure(DomainError.Unreachable)
            runCurrent()
            assertFalse(viewModel.uiState.value.showRefreshError)
        }

    @Test
    fun `a server change reads the new server and drops the open menu`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t1"))
        val viewModel = viewModel()
        viewModel.onAction(FavoritesAction.OpenMenu(viewModel.tracks().rows.single().menu))
        runCurrent()
        assertTrue(viewModel.uiState.value.menu != null)

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertNull(viewModel.uiState.value.menu)
        assertTrue(repository.observed.any { it.first == "other" })
        assertEquals(RefreshCall("other", force = false), repository.calls.last())
    }

    @Test
    fun `no server reads nothing and stays loading`() = runTest(scheduler) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()

        assertEquals(FavoritesContent.Loading, viewModel.content())
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun `the menu of a track names its artist, one entry per cached artist when there are several`() =
        runTest(scheduler) {
            repository.tracks.value = listOf(
                track("one", artists = listOf(FavoriteArtistRef("ar1", ""))),
                track(
                    "many",
                    artists = listOf(FavoriteArtistRef("ar1", "Mira Vale"), FavoriteArtistRef("ar2", "Odalys"))
                ),
                track("unnamed", artists = listOf(FavoriteArtistRef("ar1", ""), FavoriteArtistRef("ar2", ""))),
                track("none")
            )
            val viewModel = viewModel()
            val menus = viewModel.tracks().rows.associate { it.key to it.menu.artists.toList() }

            assertEquals(listOf(MaigoMenuArtist("ar1", "Mira Vale")), menus["track-one"])
            assertEquals(
                listOf(MaigoMenuArtist("ar1", "Mira Vale"), MaigoMenuArtist("ar2", "Odalys")),
                menus["track-many"]
            )
            assertEquals(listOf(MaigoMenuArtist("ar1", "Mira Vale")), menus["track-unnamed"])
            assertEquals(emptyList<MaigoMenuArtist>(), menus["track-none"])
        }

    @Test
    fun `the menu targets say favorite and carry the pending flag and the album artist id`() = runTest(scheduler) {
        repository.tracks.value = listOf(track("t1", state = Waiting))
        repository.albums.value = listOf(album("al1", artistId = "ar9"))
        repository.artists.value = listOf(artist("ar1", albumCount = 3))
        val viewModel = viewModel()

        val trackTarget = viewModel.tracks().rows.single().menu.target as MenuTarget.Track
        assertTrue(trackTarget.favorite)
        assertTrue(trackTarget.favoritePending)
        assertEquals("al-t1", trackTarget.albumId)

        select(viewModel, FavoritesTab.Albums)
        val albumRow = (viewModel.content() as FavoritesContent.Albums).rows.single()
        val albumTarget = albumRow.menu.target as MenuTarget.Album
        assertEquals("ar9", albumTarget.artistId)
        assertTrue(albumTarget.favorite)

        select(viewModel, FavoritesTab.Artists)
        val artistRow = (viewModel.content() as FavoritesContent.Artists).rows.single()
        val artistTarget = artistRow.menu.target as MenuTarget.Artist
        assertEquals(3, artistTarget.albumCount)
    }

    @Test
    fun `the open menu follows its item and its star and pin changes go through the item actions`() =
        runTest(scheduler) {
            repository.tracks.value = listOf(track("t1"))
            val viewModel = viewModel()

            viewModel.onAction(FavoritesAction.OpenMenu(viewModel.tracks().rows.single().menu))
            runCurrent()
            viewModel.onAction(FavoritesAction.MenuToggleFavorite)
            viewModel.onAction(FavoritesAction.MenuTogglePin)
            runCurrent()

            assertEquals("srv", itemActions.favorites.single().first)
            assertEquals("t1", itemActions.favorites.single().second.id)
            assertEquals(1, itemActions.pins.size)
            assertTrue((viewModel.uiState.value.menu?.target as MenuTarget.Track).favorite)

            viewModel.onAction(FavoritesAction.CloseMenu)
            runCurrent()
            assertNull(viewModel.uiState.value.menu)
        }

    @Test
    fun `durations read as minutes and seconds, or with hours`() {
        assertEquals("3:45", durationText(225_000L))
        assertEquals("1:02:03", durationText(3_723_000L))
        assertEquals("0:00", durationText(-5L))
    }
}
