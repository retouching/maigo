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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.QuickPick
import party.maigo.music.core.model.home.QuickPickArtist
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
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
        hasFavorites = false,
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

    private fun pick(id: String, artistIds: List<String> = listOf("ar-$id"), artists: String = "Artist $id") =
        QuickPick(
            id,
            "Track $id",
            artists,
            CoverArt("srv", "cv-$id"),
            "al-$id",
            isFavorite = false,
            artistIds.map {
                QuickPickArtist(it, "")
            }
        )

    private fun links(vararg artists: Pair<String, String>) = artists.map { QuickPickArtist(it.first, it.second) }

    @Test
    fun `a new account shows eight random tracks in the grid, without a favorites tile`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(quickPicks = (1..10).map { pick("t$it") }, newest = listOf(card("n1")))
            val viewModel = viewModel()

            val loaded = viewModel.loaded()
            assertEquals((1..8).map { "tile-track-t$it" }, loaded.tileRows.flatten().map { it.key })
            assertEquals(listOf(2, 2, 2, 2), loaded.tileRows.map { it.size })
        }

    @Test
    fun `with a starred track the grid is the favorites tile then seven tracks`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(hasFavorites = true, quickPicks = (1..10).map { pick("t$it") })
        val viewModel = viewModel()

        val tiles = viewModel.loaded().tileRows.flatten()
        assertEquals(listOf("tile-favorites") + (1..7).map { "tile-track-t$it" }, tiles.map { it.key })
        assertEquals(HomeTileUi.Favorites, tiles[0])
    }

    @Test
    fun `plays without a favorite still give the favorites tile first, then seven tracks`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(hasPlays = true, quickPicks = (1..10).map { pick("t$it") })
            val viewModel = viewModel()

            assertEquals(
                listOf("tile-favorites") + (1..7).map { "tile-track-t$it" },
                viewModel.loaded().tileRows.flatten().map { it.key }
            )
        }

    @Test
    fun `neither a play nor a favorite gives eight tracks and no favorites tile`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(quickPicks = (1..10).map { pick("t$it") })
        val viewModel = viewModel()

        val keys = viewModel.loaded().tileRows.flatten().map { it.key }
        assertEquals((1..8).map { "tile-track-t$it" }, keys)
        assertFalse("tile-favorites" in keys)
    }

    @Test
    fun `a track menu names the artists the cache knows, or opens the first one under the generic entry`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(
                quickPicks = listOf(
                    pick("t1").copy(artists = "A, B", artistLinks = links("a" to "A", "b" to "B")),
                    pick("t2").copy(artists = "C, D", artistLinks = links("c" to "", "d" to "")),
                    pick("t3").copy(artists = "E", artistLinks = links("e" to "")),
                    pick("t4").copy(artists = "F", artistLinks = emptyList())
                )
            )
            val viewModel = viewModel()

            val tiles = viewModel.loaded().tileRows.flatten().map { it as HomeTileUi.Track }
            assertEquals(listOf(MaigoMenuArtist("a", "A"), MaigoMenuArtist("b", "B")), tiles[0].menuArtists)
            assertEquals(listOf(MaigoMenuArtist("c", "C, D")), tiles[1].menuArtists)
            assertEquals(listOf(MaigoMenuArtist("e", "E")), tiles[2].menuArtists)
            assertTrue(tiles[3].menuArtists.isEmpty())
            assertTrue(tiles[3].menu.artists.isEmpty())
        }

    @Test
    fun `fewer picks than the grid holds give a short last row`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(hasFavorites = true, quickPicks = listOf(pick("t1"), pick("t2")))
        val viewModel = viewModel()

        assertEquals(listOf(2, 1), viewModel.loaded().tileRows.map { it.size })
    }

    @Test
    fun `a track tile carries its title, artists, placeholder and menu target`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(
            quickPicks = listOf(
                QuickPick(
                    id = "t1",
                    title = "Marée",
                    artists = "Lune Rousse, Nils",
                    cover = CoverArt("srv", "cv1"),
                    albumId = "al1",
                    isFavorite = true,
                    artistLinks = listOf(QuickPickArtist("ar1", ""), QuickPickArtist("ar2", ""))
                ),
                QuickPick("t2", "Bare", "", null, null, false)
            )
        )
        val viewModel = viewModel()

        val tiles = viewModel.loaded().tileRows.flatten().map { it as HomeTileUi.Track }
        assertEquals("Marée", tiles[0].title)
        assertEquals("Lune Rousse, Nils", tiles[0].subtitle)
        assertEquals(coverPlaceholderFor("cv1"), tiles[0].placeholder)
        assertEquals(
            MenuTarget.Track(
                id = "t1",
                title = "Marée",
                artists = listOf(ArtistLink("ar1", ArtistRole.ARTIST), ArtistLink("ar2", ArtistRole.ARTIST)),
                albumId = "al1",
                cover = CoverArt("srv", "cv1"),
                favorite = true
            ),
            tiles[0].menu
        )
        assertEquals(listOf(MaigoMenuArtist("ar1", "Lune Rousse, Nils")), tiles[0].menuArtists)
        assertNull(tiles[1].subtitle)
        assertEquals(coverPlaceholderFor("t2"), tiles[1].placeholder)
        assertTrue(tiles[1].menuArtists.isEmpty())
        assertNull(tiles[1].menu.albumId)
    }

    @Test
    fun `a long press on a track opens its menu with the header text and the artists to open`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(quickPicks = listOf(pick("t1")))
            val viewModel = viewModel()
            val tile = viewModel.loaded().tileRows[0][0] as HomeTileUi.Track

            viewModel.onAction(HomeAction.OpenMenu(tile.menu, tile.subtitle.orEmpty(), tile.menuArtists))
            runCurrent()

            val menu = viewModel.uiState.value.menu
            assertEquals(tile.menu, menu?.target)
            assertEquals("Artist t1", menu?.subtitle)
            assertEquals(tile.menuArtists, menu?.artists)
            viewModel.onAction(HomeAction.CloseMenu)
            runCurrent()
            assertNull(viewModel.uiState.value.menu)
        }

    @Test
    fun `a library with only quick picks is not an empty library`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy(quickPicks = listOf(pick("t1")))
        val viewModel = viewModel()

        viewModel.loaded()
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
        home.content.value = blank.copy(hasFavorites = true, recent = listOf(card("r1")))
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
    fun `decades alone do not make a library`() = runTest(dispatcher.scheduler) {
        home.content.value = blank.copy()
        val viewModel = viewModel()

        assertEquals(HomeUiContent.EmptyLibrary, viewModel.uiState.value.content)
    }

    private fun everything() = blank.copy(
        hasFavorites = true,
        quickPicks = listOf(pick("t1"), pick("t2")),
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
    fun `the albums chip keeps the album sections and drops the tracks grid`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Albums))
        runCurrent()

        assertEquals(HomeFilter.Albums, viewModel.uiState.value.filter)
        val loaded = viewModel.loaded()
        assertTrue(loaded.tileRows.isEmpty())
        assertEquals(1, loaded.recent.size)
        assertEquals(1, loaded.newest.size)
        assertEquals(1, loaded.random.size)
        assertEquals(1, loaded.genreRows.size)
        assertEquals(4, loaded.decades.size)
        assertTrue(loaded.artists.isEmpty())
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
        home.content.value = everything().copy(artists = emptyList())
        val viewModel = viewModel()

        assertEquals(listOf(HomeFilter.All, HomeFilter.Albums), viewModel.uiState.value.filters)
    }

    @Test
    fun `the albums chip is hidden when there is no album section, whatever the grid holds`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(hasFavorites = true, quickPicks = listOf(pick("t1")))
            val viewModel = viewModel()

            assertEquals(listOf(HomeFilter.All), viewModel.uiState.value.filters)
        }

    @Test
    fun `a chip hidden then refilled does not come back selected`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()
        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Artists))
        runCurrent()

        home.content.value = everything().copy(artists = emptyList())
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
    fun `every chip is shown when its filter has something, playlists never`() = runTest(dispatcher.scheduler) {
        home.content.value = everything()
        val viewModel = viewModel()

        assertEquals(listOf(HomeFilter.All, HomeFilter.Albums, HomeFilter.Artists), viewModel.uiState.value.filters)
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
        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Artists))
        runCurrent()
        assertEquals(HomeFilter.Artists, viewModel.uiState.value.filter)

        home.content.value = everything().copy(artists = emptyList())
        runCurrent()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
        assertEquals(3, viewModel.loaded().tileRows.flatten().size)
    }

    @Test
    fun `selecting a hidden chip shows all`() = runTest(dispatcher.scheduler) {
        home.content.value = everything().copy(artists = emptyList())
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.SelectFilter(HomeFilter.Artists))
        runCurrent()

        assertEquals(HomeFilter.All, viewModel.uiState.value.filter)
        assertEquals(3, viewModel.loaded().tileRows.flatten().size)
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
        home.content.value = blank.copy(hasFavorites = true, recent = listOf(card("r1")))
        val viewModel = viewModel()

        assertEquals(null, viewModel.uiState.value.menu)
    }

    @Test
    fun `a long press opens the menu on the current server and closing it removes it`() =
        runTest(dispatcher.scheduler) {
            home.content.value = blank.copy(hasFavorites = true, recent = listOf(card("r1")))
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
            home.content.value = blank.copy(hasFavorites = true, recent = listOf(card("r1")))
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
        home.content.value = blank.copy(hasFavorites = true, recent = listOf(card("r1")))
        val viewModel = viewModel()

        viewModel.onAction(HomeAction.ToggleFavorite)
        viewModel.onAction(HomeAction.TogglePin)
        runCurrent()

        assertTrue(itemActions.favorites.isEmpty() && itemActions.pins.isEmpty())
    }
}
