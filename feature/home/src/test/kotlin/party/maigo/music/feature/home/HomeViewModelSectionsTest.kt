package party.maigo.music.feature.home

import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CategoryTile
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.TestDispatcherExtension
import party.maigo.music.core.testing.TestDispatcherProvider

/** The sections, the chips and the item menu of the home view model. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelSectionsTest {
    companion object {
        @JvmField
        @RegisterExtension
        val dispatcher = TestDispatcherExtension()
    }

    private val servers = FakeServerRepository()
    private val home = FakeHomeRepository()
    private val itemActions = FakeItemActions()
    private val status = ConnectivityStatus(FakeConnectivityMonitor(), ServerReachability())
    private val clock = FakeClock(0L, ZoneId.of("Asia/Tokyo"))

    private val blank = HomeContent(
        tiles = emptyList(),
        categoryTiles = emptyList(),
        quickPicks = emptyList(),
        recent = emptyList(),
        latestFromTopArtists = emptyList(),
        newest = emptyList(),
        random = emptyList(),
        artists = emptyList(),
        genreRows = emptyList(),
        isEmptyCache = false
    )

    private fun TestScope.viewModel(): HomeViewModel {
        val viewModel = HomeViewModel(
            servers,
            home,
            itemActions,
            status,
            clock,
            TestDispatcherProvider(dispatcher.dispatcher)
        )
        viewModel.onAction(HomeAction.Opened)
        backgroundScope.launch(dispatcher.dispatcher) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun card(id: String) = AlbumCard(id, "Album $id", "Artist $id", CoverArt("srv", "cv-$id"))

    private fun HomeViewModel.loaded() = assertInstanceOf(HomeUiContent.Loaded::class.java, uiState.value.content)

    @Test
    fun `a new account shows the category tiles in the tile grid with a stable genre gradient`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(
                categoryTiles = listOf(
                    CategoryTile.Random,
                    CategoryTile.GenreTile("Jazz"),
                    CategoryTile.GenreTile("Rock")
                ),
                newest = listOf(card("n1"))
            )
            val viewModel = viewModel()

            val loaded = viewModel.loaded()
            assertEquals(
                listOf("category-random", "category-genre-Jazz", "category-genre-Rock"),
                loaded.tileRows.flatten().map { it.key }
            )
            assertEquals(listOf(2, 1), loaded.tileRows.map { it.size })
            assertEquals(HomeTileUi.Random, loaded.tileRows[0][0])
            val jazz = loaded.tileRows[0][1] as HomeTileUi.Genre
            assertEquals("Jazz", jazz.name)
            assertEquals(coverPlaceholderFor("genre-Jazz"), jazz.placeholder)
            assertFalse(jazz.placeholder == (loaded.tileRows[1][0] as HomeTileUi.Genre).placeholder)
        }

    @Test
    fun `maps random, artists, the four decades and the genre rows with their stable keys`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(
                newest = listOf(card("n1")),
                random = listOf(card("x1"), card("x2")),
                artists = listOf(ArtistCard("ar1", "Mira", CoverArt("srv", "ac1")), ArtistCard("ar2", "Nils", null)),
                genreRows = listOf(GenreRow("Jazz", listOf(card("j1"))), GenreRow("Rock", listOf(card("j1"))))
            )
            val viewModel = viewModel()

            val loaded = viewModel.loaded()
            assertEquals(listOf("random-x1", "random-x2"), loaded.random.map { it.key })
            assertEquals(listOf("artist-ar1", "artist-ar2"), loaded.artists.map { it.key })
            assertEquals(coverPlaceholderFor("ac1"), loaded.artists[0].placeholder)
            assertEquals(coverPlaceholderFor("ar2"), loaded.artists[1].placeholder)
            assertEquals(
                MenuTarget.Artist("ar1", "Mira", 0, CoverArt("srv", "ac1"), favorite = false, pinned = false),
                loaded.artists[0].menu
            )
            assertEquals(
                listOf("decade-2020", "decade-2010", "decade-2000", "decade-1990"),
                loaded.decades.map { it.key }
            )
            assertEquals(
                listOf(Decade.From2020, Decade.Y2010s, Decade.Y2000s, Decade.Exact(1990)),
                loaded.decades.map { it.decade }
            )
            assertEquals(listOf(2020, 2010, 2000, 1990), loaded.decades.map { it.year })
            assertEquals(listOf("Jazz", "Rock"), loaded.genreRows.map { it.name })
            assertEquals(listOf("genre-Jazz-j1"), loaded.genreRows[0].albums.map { it.key })
            assertEquals(listOf("genre-Rock-j1"), loaded.genreRows[1].albums.map { it.key })
        }

    @Test
    fun `an album card carries the menu target of its album`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites), recent = listOf(card("r1")))
        val viewModel = viewModel()

        assertEquals(
            MenuTarget.Album("r1", "Album r1", "Artist r1", null, CoverArt("srv", "cv-r1"), false, false),
            viewModel.loaded().recent[0].menu
        )
    }

    @Test
    fun `the album menu target carries the artist id of the card`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(newest = listOf(AlbumCard("n1", "N", "Duo", null, artistId = "ar1")))
        val viewModel = viewModel()

        assertEquals("ar1", viewModel.loaded().newest[0].menu.artistId)
    }

    @Test
    fun `an album tile menu carries the artist id`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(tiles = listOf(HomeTile.AlbumTile("a1", "A", null, artistId = "ar7")))
        val viewModel = viewModel()

        assertEquals(
            "ar7",
            ((viewModel.loaded().tileRows[0][0]) as HomeTileUi.Media).menu.let {
                (it as MenuTarget.Album).artistId
            }
        )
    }

    @Test
    fun `decades alone do not make a library`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy()
        val viewModel = viewModel()

        assertEquals(HomeUiContent.EmptyLibrary, viewModel.uiState.value.content)
    }

    private fun everything() = blank.copy(
        tiles = listOf(
            HomeTile.Favorites,
            HomeTile.PlaylistTile("p1", "Mix", null),
            HomeTile.AlbumTile("a1", "Album one", null)
        ),
        recent = listOf(card("r1")),
        newest = listOf(card("n1")),
        random = listOf(card("x1")),
        artists = listOf(ArtistCard("ar1", "Mira", null)),
        genreRows = listOf(GenreRow("Jazz", listOf(card("j1"))))
    )

    @Test
    fun `all shows every section`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
        val loaded = viewModel.loaded()
        assertEquals(3, loaded.tileRows.flatten().size)
        assertEquals(1, loaded.artists.size)
        assertEquals(4, loaded.decades.size)
    }

    @Test
    fun `the albums chip keeps the album tiles and the album sections`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Albums))
        runCurrent()

        assertEquals(HomeFilter.Albums, viewModel.uiState.value.filter)
        val loaded = viewModel.loaded()
        assertEquals(listOf("tile-album-a1"), loaded.tileRows.flatten().map { it.key })
        assertEquals(1, loaded.recent.size)
        assertEquals(1, loaded.newest.size)
        assertEquals(1, loaded.random.size)
        assertEquals(1, loaded.genreRows.size)
        assertEquals(4, loaded.decades.size)
        assertTrue(loaded.artists.isEmpty())
    }

    @Test
    fun `the playlists chip keeps only the playlist tiles`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Playlists))
        runCurrent()

        val loaded = viewModel.loaded()
        assertEquals(listOf("tile-playlist-p1"), loaded.tileRows.flatten().map { it.key })
        assertTrue(loaded.recent.isEmpty() && loaded.newest.isEmpty() && loaded.random.isEmpty())
        assertTrue(loaded.artists.isEmpty() && loaded.decades.isEmpty() && loaded.genreRows.isEmpty())
    }

    @Test
    fun `the artists chip keeps only the artists section`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Artists))
        runCurrent()

        val loaded = viewModel.loaded()
        assertEquals(listOf("artist-ar1"), loaded.artists.map { it.key })
        assertTrue(loaded.tileRows.isEmpty() && loaded.recent.isEmpty() && loaded.random.isEmpty())
        assertTrue(loaded.decades.isEmpty() && loaded.genreRows.isEmpty())
    }

    @Test
    fun `a chip whose filter would show nothing is hidden, all always stays`() = runTest(dispatcher.scheduler) {
        home.content.value = everything().copy(tiles = listOf(HomeTile.Favorites), artists = emptyList())
        val viewModel = viewModel()

        assertEquals(listOf(HomeFilter.All, HomeFilter.Albums), viewModel.uiState.value.filters)
    }

    @Test
    fun `the albums chip is hidden when there is no album tile nor album section`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites, HomeTile.PlaylistTile("p1", "Mix", null)))
        val viewModel = viewModel()

        assertEquals(listOf(HomeFilter.All, HomeFilter.Playlists), viewModel.uiState.value.filters)
    }

    @Test
    fun `a chip hidden then refilled does not come back selected`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()
        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Playlists))
        runCurrent()

        home.content.value = everything().copy(tiles = listOf(HomeTile.Favorites))
        runCurrent()
        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)

        home.content.value = everything()
        runCurrent()
        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
    }

    @Test
    fun `outside the loaded state only the all chip is shown`() = runTest(dispatcher.scheduler) {
        home.content.value = blank
        val viewModel = viewModel()

        assertEquals(HomeUiContent.EmptyLibrary, viewModel.uiState.value.content)
        assertEquals(listOf(HomeFilter.All), viewModel.uiState.value.filters)
    }

    @Test
    fun `every chip is shown when every filter has something`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        assertEquals(HomeFilter.entries, viewModel.uiState.value.filters)
    }

    @Test
    fun `the fixed decades alone do not keep the albums chip`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(artists = listOf(ArtistCard("ar1", "Mira", null)))
        val viewModel = viewModel()

        assertEquals(listOf(HomeFilter.All, HomeFilter.Artists), viewModel.uiState.value.filters)
    }

    @Test
    fun `the selected chip falls back to all when its filter empties`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()
        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Playlists))
        runCurrent()
        assertEquals(HomeFilter.Playlists, viewModel.uiState.value.filter)

        home.content.value = everything().copy(tiles = listOf(HomeTile.Favorites, HomeTile.AlbumTile("a1", "A", null)))
        runCurrent()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
        assertEquals(2, viewModel.loaded().tileRows.flatten().size)
    }

    @Test
    fun `selecting a hidden chip shows all`() = runTest(dispatcher.scheduler) {
        home.content.value = everything().copy(tiles = listOf(HomeTile.Favorites))
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Playlists))
        runCurrent()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
        assertEquals(1, viewModel.loaded().tileRows.flatten().size)
    }

    @Test
    fun `the chip goes back to all when the server changes`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()
        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Artists))
        runCurrent()

        servers.state.value = ServerState.Present(FakeServerRepository.server("other"))
        runCurrent()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
    }

    private val albumTarget = MenuTarget.Album("r1", "Album r1", "Artist r1", null, null, false, false)

    @Test
    fun `no menu is open at first`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites), recent = listOf(card("r1")))
        val viewModel = viewModel()

        assertEquals(null, viewModel.uiState.value.menu)
    }

    @Test
    fun `a long press opens the menu on the current server and closing it removes it`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites), recent = listOf(card("r1")))
            val viewModel = viewModel()

            viewModel.onAction(HomeAction.OpenMenu(albumTarget))
            runCurrent()

            assertEquals(albumTarget, viewModel.uiState.value.menu?.target)
            assertEquals(listOf("srv" to albumTarget), itemActions.observed.toList())

            viewModel.onAction(HomeAction.CloseMenu)
            runCurrent()
            assertEquals(null, viewModel.uiState.value.menu)
        }

    @Test
    fun `the menu entries flip the star and the pin of the open target and the menu follows`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites), recent = listOf(card("r1")))
            val viewModel = viewModel()
            viewModel.onAction(HomeAction.OpenMenu(albumTarget))
            runCurrent()

            viewModel.onAction(HomeAction.ToggleFavorite)
            runCurrent()
            viewModel.onAction(HomeAction.TogglePin)
            runCurrent()

            assertEquals(listOf("srv" to albumTarget), itemActions.favorites.toList())
            assertEquals(1, itemActions.pins.size)
            val menu = viewModel.uiState.value.menu?.target as MenuTarget.Album
            assertTrue(menu.favorite)
            assertTrue(menu.pinned)
        }

    @Test
    fun `toggling without an open menu does nothing`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(tiles = listOf(HomeTile.Favorites), recent = listOf(card("r1")))
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.ToggleFavorite)
        viewModel.onAction(HomeAction.TogglePin)
        runCurrent()

        assertTrue(itemActions.favorites.isEmpty() && itemActions.pins.isEmpty())
    }
}
