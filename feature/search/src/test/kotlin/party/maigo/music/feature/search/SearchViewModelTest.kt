package party.maigo.music.feature.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.search.RecentSearch
import party.maigo.music.core.model.search.SearchArtistRef
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchSort
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.feature.search.fakes.FakeItemActions
import party.maigo.music.feature.search.fakes.FakeSearchRepository
import party.maigo.music.feature.search.fakes.FakeServerRepository
import party.maigo.music.feature.search.fakes.SearchFixtures.album
import party.maigo.music.feature.search.fakes.SearchFixtures.artist
import party.maigo.music.feature.search.fakes.SearchFixtures.results
import party.maigo.music.feature.search.fakes.SearchFixtures.track

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)
    private val servers = FakeServerRepository()
    private val repository = FakeSearchRepository()
    private val itemActions = FakeItemActions()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SearchViewModel {
        val viewModel = SearchViewModel(servers, repository, itemActions, TestDispatcherProvider(main))
        // The state is shared while collected, as the screen does.
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return viewModel
    }

    private fun TestScope.type(viewModel: SearchViewModel, text: String) {
        viewModel.onAction(SearchAction.QueryChanged(text))
        runCurrent()
    }

    private fun TestScope.settle() = advanceTimeBy(FakeSearchRepository.SERVER_DELAY_MILLIS + 1).also { runCurrent() }

    @Test
    fun `a blank query asks nothing and shows the recent searches`() = runTest(main) {
        repository.recents.value = listOf(RecentSearch("nuit"), RecentSearch("velvet"))
        val viewModel = viewModel()
        type(viewModel, "   ")
        val state = viewModel.uiState.value
        assertEquals(listOf("nuit", "velvet"), state.recents)
        assertNull(state.results)
        assertFalse(state.isSearching)
        assertTrue(repository.started.isEmpty())
    }

    @Test
    fun `a new query cancels the previous one before its server call`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "nu")
        advanceTimeBy(100)
        type(viewModel, "nui")
        advanceTimeBy(100)
        type(viewModel, "nuit")
        settle()
        assertEquals(listOf("nu", "nui", "nuit"), repository.started.toList())
        assertEquals(listOf("nuit"), repository.completed.toList())
    }

    @Test
    fun `the query is trimmed before it is asked`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "  nuit ")
        assertEquals(listOf("nuit"), repository.started.toList())
        assertEquals("  nuit ", viewModel.uiState.value.query)
    }

    @Test
    fun `the busy flag follows the server call`() = runTest(main) {
        repository.answers["nuit"] = results(tracks = listOf(track("1")))
        val viewModel = viewModel()
        type(viewModel, "nuit")
        assertTrue(viewModel.uiState.value.busy)
        settle()
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun `a one character query reaches the repository, whose threshold decides`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "é")
        assertEquals(listOf("é"), repository.started.toList())
        assertTrue(viewModel.uiState.value.isSearching)
    }

    @Test
    fun `the previous rows stay without the busy bar while the next query waits for its first answer`() =
        runTest(main) {
            repository.answers["nuit"] = results(tracks = listOf(track("1")))
            val viewModel = viewModel()
            type(viewModel, "nuit")
            settle()
            assertFalse(viewModel.uiState.value.busy)
            repository.hold = true
            type(viewModel, "nuits")
            val state = viewModel.uiState.value
            assertFalse(state.busy)
            assertEquals(1, state.results?.tracks?.size)
            assertNull(state.noResultsFor)
        }

    @Test
    fun `a track menu names its artists, one entry each when there are several`() = runTest(main) {
        repository.answers["nuit"] = results(
            tracks = listOf(
                track("1", artists = listOf(SearchArtistRef("ar1", "Mira Vale"))),
                track("2", artists = listOf(SearchArtistRef("ar1", "Mira Vale"), SearchArtistRef("ar2", "Odalys"))),
                track("3", artists = listOf(SearchArtistRef("ar1", ""), SearchArtistRef("ar2", ""))),
                track("4", artists = listOf(SearchArtistRef("ar9", "")))
            )
        )
        val viewModel = viewModel()
        type(viewModel, "nuit")
        val menus = checkNotNull(viewModel.uiState.value.results).tracks.map { it.menu }
        // The all chip keeps three rows: 1, 2 and 3.
        assertEquals(listOf(MaigoMenuArtist("ar1", "Mira Vale")), menus[0].artists)
        assertEquals(
            listOf(MaigoMenuArtist("ar1", "Mira Vale"), MaigoMenuArtist("ar2", "Odalys")),
            menus[1].artists
        )
        assertEquals(listOf(MaigoMenuArtist("ar1", "Mira Vale")), menus[2].artists)
        viewModel.onAction(SearchAction.SelectFilter(SearchFilter.Tracks))
        runCurrent()
        val single = checkNotNull(viewModel.uiState.value.results).tracks[3].menu
        assertEquals(listOf(MaigoMenuArtist("ar9", "Mira Vale")), single.artists)
        assertEquals(listOf("ar9"), (single.target as MenuTarget.Track).artists.map { it.artistId })
    }

    @Test
    fun `a track without artist link has no artist entry and an album menu carries its artist`() = runTest(main) {
        repository.answers["nuit"] =
            results(tracks = listOf(track("1")), albums = listOf(album("b1", artistId = "ar7")))
        val viewModel = viewModel()
        type(viewModel, "nuit")
        val shown = checkNotNull(viewModel.uiState.value.results)
        assertTrue(shown.tracks.single().menu.artists.isEmpty())
        assertEquals("ar7", (shown.albums.single().menu.target as MenuTarget.Album).artistId)
    }

    @Test
    fun `the all chip groups the kinds and keeps three rows of each`() = runTest(main) {
        repository.answers["nuit"] = results(
            tracks = (1..5).map { track("t$it") },
            artists = listOf(artist("a1")),
            albums = (1..4).map { album("b$it") }
        )
        val viewModel = viewModel()
        type(viewModel, "nuit")
        val shown = checkNotNull(viewModel.uiState.value.results)
        assertEquals(3, shown.tracks.size)
        assertEquals(1, shown.artists.size)
        assertEquals(3, shown.albums.size)
        assertTrue(shown.moreTracks)
        assertFalse(shown.moreArtists)
        assertTrue(shown.moreAlbums)
    }

    @Test
    fun `a chip keeps one kind whole without a new search`() = runTest(main) {
        repository.answers["nuit"] = results(
            tracks = (1..5).map { track("t$it") },
            artists = listOf(artist("a1")),
            albums = listOf(album("b1"))
        )
        val viewModel = viewModel()
        type(viewModel, "nuit")
        viewModel.onAction(SearchAction.SelectFilter(SearchFilter.Tracks))
        runCurrent()
        val shown = checkNotNull(viewModel.uiState.value.results)
        assertEquals(5, shown.tracks.size)
        assertTrue(shown.artists.isEmpty())
        assertTrue(shown.albums.isEmpty())
        assertFalse(shown.moreTracks)
        assertEquals(listOf("nuit"), repository.started.toList())
    }

    @Test
    fun `the sort reorders the albums without a new search`() = runTest(main) {
        repository.answers["nuit"] = results(
            albums = listOf(
                album("b1", name = "Zenith", year = 2023),
                album("b2", name = "Aube", year = 2012),
                album("b3", name = "Marée", year = 2019)
            )
        )
        val viewModel = viewModel()
        type(viewModel, "nuit")
        viewModel.onAction(SearchAction.SelectFilter(SearchFilter.Albums))
        viewModel.onAction(SearchAction.SelectSort(SearchSort.AToZ))
        runCurrent()
        assertEquals(listOf("Aube", "Marée", "Zenith"), viewModel.uiState.value.results?.albums?.map { it.name })
        viewModel.onAction(SearchAction.SelectSort(SearchSort.Year))
        runCurrent()
        assertEquals(listOf("Zenith", "Marée", "Aube"), viewModel.uiState.value.results?.albums?.map { it.name })
        viewModel.onAction(SearchAction.SelectSort(SearchSort.Relevance))
        runCurrent()
        assertEquals(listOf("Zenith", "Aube", "Marée"), viewModel.uiState.value.results?.albums?.map { it.name })
        assertEquals(listOf("nuit"), repository.started.toList())
    }

    @Test
    fun `an empty answer names the query it answers`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "zqxw")
        // The cache found nothing but the server is still being asked: no « No results » yet.
        assertNull(viewModel.uiState.value.noResultsFor)
        settle()
        assertEquals("zqxw", viewModel.uiState.value.noResultsFor)
        type(viewModel, "zqxwv")
        // The answer of the previous query is kept until the next one arrives, but never named for another text.
        assertNull(viewModel.uiState.value.noResultsFor)
        settle()
        assertEquals("zqxwv", viewModel.uiState.value.noResultsFor)
    }

    @Test
    fun `no empty state shows while something is found or nothing was asked`() = runTest(main) {
        repository.answers["nuit"] = results(tracks = listOf(track("1")))
        val viewModel = viewModel()
        assertNull(viewModel.uiState.value.noResultsFor)
        type(viewModel, "nuit")
        assertNull(viewModel.uiState.value.noResultsFor)
        type(viewModel, "nuits")
        settle()
        // "nuits" has no answer in the fake: empty for that very query.
        assertEquals("nuits", viewModel.uiState.value.noResultsFor)
        type(viewModel, "")
        assertNull(viewModel.uiState.value.noResultsFor)
        assertNull(viewModel.uiState.value.results)
    }

    @Test
    fun `a submitted query is recorded for the current server`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "nuit")
        viewModel.onAction(SearchAction.Submit)
        runCurrent()
        assertEquals(listOf("srv" to "nuit"), repository.recorded.toList())
    }

    @Test
    fun `a recent search fills the query, bumps the set key and counts as validated`() = runTest(main) {
        val viewModel = viewModel()
        val before = viewModel.uiState.value.querySetKey
        viewModel.onAction(SearchAction.SelectRecent("velvet"))
        runCurrent()
        val state = viewModel.uiState.value
        assertEquals("velvet", state.query)
        assertTrue(state.querySetKey > before)
        assertEquals(listOf("velvet"), repository.started.toList())
        assertEquals(listOf("srv" to "velvet"), repository.recorded.toList())
    }

    @Test
    fun `typing does not bump the set key`() = runTest(main) {
        val viewModel = viewModel()
        type(viewModel, "nuit")
        assertEquals(0, viewModel.uiState.value.querySetKey)
    }

    @Test
    fun `a recent search is removed and all of them are cleared`() = runTest(main) {
        val viewModel = viewModel()
        viewModel.onAction(SearchAction.DeleteRecent("nuit"))
        viewModel.onAction(SearchAction.ClearRecents)
        runCurrent()
        assertEquals(listOf("srv" to "nuit"), repository.deleted.toList())
        assertEquals(listOf("srv"), repository.cleared.toList())
    }

    @Test
    fun `no server means no search and no change`() = runTest(main) {
        servers.state.value = ServerState.None
        val viewModel = viewModel()
        type(viewModel, "nuit")
        viewModel.onAction(SearchAction.Submit)
        viewModel.onAction(SearchAction.ClearRecents)
        runCurrent()
        assertTrue(repository.started.isEmpty())
        assertTrue(repository.recorded.isEmpty())
        assertTrue(repository.cleared.isEmpty())
    }

    @Test
    fun `the menu follows its item, stars it and closes with the server`() = runTest(main) {
        repository.answers["nuit"] = results(albums = listOf(album("b1")))
        val viewModel = viewModel()
        type(viewModel, "nuit")
        val menu = checkNotNull(viewModel.uiState.value.results).albums.single().menu
        viewModel.onAction(SearchAction.OpenMenu(menu))
        runCurrent()
        assertEquals(menu.target, viewModel.uiState.value.menu?.target)
        viewModel.onAction(SearchAction.MenuToggleFavorite)
        runCurrent()
        assertEquals("srv", itemActions.favorites.single().first)
        assertTrue((viewModel.uiState.value.menu?.target as MenuTarget.Album).favorite)
        viewModel.onAction(SearchAction.MenuTogglePin)
        runCurrent()
        assertEquals(1, itemActions.pins.size)
        servers.state.value = ServerState.None
        runCurrent()
        assertNull(viewModel.uiState.value.menu)
    }

    @Test
    fun `a menu closes on request`() = runTest(main) {
        repository.answers["nuit"] = results(tracks = listOf(track("1")))
        val viewModel = viewModel()
        type(viewModel, "nuit")
        viewModel.onAction(SearchAction.OpenMenu(checkNotNull(viewModel.uiState.value.results).tracks.single().menu))
        runCurrent()
        assertTrue(viewModel.uiState.value.menu?.target is MenuTarget.Track)
        viewModel.onAction(SearchAction.CloseMenu)
        runCurrent()
        assertNull(viewModel.uiState.value.menu)
    }

    @Test
    fun `a track row keeps its album for the menu and shows its length`() = runTest(main) {
        repository.answers["nuit"] = results(tracks = listOf(track("1")))
        val viewModel = viewModel()
        type(viewModel, "nuit")
        val row = checkNotNull(viewModel.uiState.value.results).tracks.single()
        assertEquals("3:33", row.durationText)
        assertEquals("al-1", (row.menu.target as MenuTarget.Track).albumId)
    }
}
