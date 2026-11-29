package party.maigo.music.feature.library.tab

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.library.LibraryLoadException
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.feature.library.fakes.LibraryFixtures.albumItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.artistItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.pin
import party.maigo.music.feature.library.fakes.LibraryFixtures.playlistItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.trackItem

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class LibraryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<LibraryAction>()
    private val opened = mutableListOf<String>()
    private lateinit var current: MutableState<LibraryUiState>

    private val ready = LibraryUiState(list = LibraryListUi(ready = true))
    private val albums = listOf(
        albumItem("al-1", "Salt and Copper", "Mira Vale", 2024),
        albumItem("al-2", "Night Ferry", "Atlas Mineur", 2019),
        albumItem("al-3", "Glass Orchard", "Ferro Lumen", 2011)
    ).map { it.toRow() }

    private val loadingStates = LoadStates(LoadState.Loading, LoadState.NotLoading(false), LoadState.NotLoading(false))

    private val ended = LoadStates(LoadState.NotLoading(true), LoadState.NotLoading(true), LoadState.NotLoading(true))

    private fun show(state: LibraryUiState, data: PagingData<LibraryRowUi> = PagingData.empty(ended)) =
        show(state, flowOf(data))

    private fun show(state: LibraryUiState, flow: Flow<PagingData<LibraryRowUi>>) {
        current = mutableStateOf(state)
        composeRule.setContent {
            MaigoTheme {
                val items = remember { flow }.collectAsLazyPagingItems()
                LibraryScreen(
                    state = current.value,
                    items = items,
                    onAction = { actions += it },
                    onOpenAlbum = { opened += "album:$it" },
                    onOpenArtist = { opened += "artist:$it" },
                    onOpenPlaylist = { opened += "playlist:$it" }
                )
            }
        }
    }

    private fun longClickLabelled(label: String) = SemanticsMatcher("long click labelled $label") {
        it.config.getOrNull(SemanticsActions.OnLongClick)?.label == label
    }

    @Test
    fun `7_1 albums in a grid under the pins, the chips and the toolbar`() {
        val tiles =
            persistentListOf(pin("al-9", name = "Morning Commute").toTile(), pin("pl-1", PinKind.Playlist).toTile())
        show(ready.copy(pins = tiles), PagingData.from(albums))

        composeRule.onNodeWithText("Library").assertIsDisplayed()
        composeRule.onNodeWithText("Pinned").assertIsDisplayed()
        composeRule.onNodeWithText("Morning Commute").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").assertIsSelected()
        composeRule.onNodeWithText("Artists").assertIsDisplayed()
        composeRule.onNodeWithText("Playlists").assertIsDisplayed()
        composeRule.onNodeWithText("Tracks").assertIsDisplayed()
        composeRule.onNodeWithText("Filters").assertIsDisplayed()
        composeRule.onNodeWithText("A-Z").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show as list").assertIsDisplayed()
        composeRule.onNodeWithText("Salt and Copper").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale").assertIsDisplayed()
        // The grid shows no « … »: the menu opens with a long press.
        composeRule.onAllNodesWithContentDescription("More actions").assertCountEquals(0)

        composeRule.onNodeWithText("Salt and Copper").performClick()
        composeRule.onNodeWithText("Night Ferry").assert(longClickLabelled("More actions"))
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("Morning Commute").performClick()
        composeRule.onNodeWithTag("pin-playlist-pl-1").performClick()
        composeRule.onNodeWithText("Morning Commute").performTouchInput { longClick() }

        assertEquals(listOf("album:al-1", "album:al-9", "playlist:pl-1"), opened)
        assertEquals(
            listOf(LibraryAction.OpenMenu(albums[1].menu), LibraryAction.OpenMenu(tiles[0].menu)),
            actions.filterIsInstance<LibraryAction.OpenMenu>()
        )
    }

    @Test
    fun `the two grid columns have the same width inside the screen margins`() {
        show(ready, PagingData.from(albums))

        val left = composeRule.onNodeWithText("Salt and Copper").fetchSemanticsNode().boundsInRoot
        val right = composeRule.onNodeWithText("Night Ferry").fetchSemanticsNode().boundsInRoot
        val density = composeRule.density.density
        assertEquals(18f, left.left / density, 0.5f)
        assertEquals(left.top, right.top, 0.5f)
        // 360dp: two columns of (360 - 2 * 18 - 12) / 2 = 156dp, 12dp apart.
        assertEquals(18f + 156f + 12f, right.left / density, 0.5f)
    }

    @Test
    fun `7_2 albums as a list with two filters, sorted by year`() {
        val state = ready.copy(
            viewMode = LibraryViewMode.List,
            sort = LibrarySort.Year,
            filters = LibraryFilters(genres = setOf("Jazz"), decades = setOf(Decade.From2020))
        )
        show(state, PagingData.from(albums))

        composeRule.onNodeWithText("2").assertIsDisplayed()
        composeRule.onNodeWithText("Year").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show as grid").performClick()
        composeRule.onNodeWithText("Mira Vale, 2024").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("More actions")[0].performClick()
        composeRule.onNodeWithText("Night Ferry").performClick()

        assertEquals(listOf(LibraryAction.ToggleViewMode, LibraryAction.OpenMenu(albums[0].menu)), actions)
        assertEquals(listOf("album:al-2"), opened)
    }

    @Test
    fun `7_3 loading shows skeletons under a usable toolbar`() {
        show(ready, PagingData.empty(loadingStates))

        assertTrue(composeRule.onAllNodesWithTag(LibraryTags.SKELETON).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
        composeRule.onNodeWithText("Filters").assertHasClickAction().performClick()
        composeRule.onNodeWithText("Favorites only").assertIsDisplayed()
    }

    @Test
    fun `7_4 the filter sheet applies each choice at once and Clear resets`() {
        val sheet = LibraryFilterSheetUi(
            decades = (Decade.Choices + Decade.Exact(1990)).map { LibraryChoice(it, it == Decade.From2020) }
                .toImmutableList(),
            genres = persistentListOf(LibraryChoice("Electro", true), LibraryChoice("Folk", false))
        )
        show(
            ready.copy(sheet = sheet, filters = LibraryFilters(decades = setOf(Decade.From2020))),
            PagingData.from(albums)
        )

        composeRule.onNodeWithText("Filters").performClick()
        composeRule.onNodeWithText("Year", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("2020 and later").assertIsDisplayed()
        composeRule.onNodeWithText("2010 to 2019").assertIsDisplayed()
        composeRule.onNodeWithText("2000 to 2009").assertIsDisplayed()
        composeRule.onNodeWithText("Before 2000").assertIsDisplayed()
        composeRule.onNodeWithText("Genre").assertIsDisplayed()
        composeRule.onNodeWithText("Favorites only").performClick()
        composeRule.onNodeWithText("1990 to 1999").performClick()
        composeRule.onNodeWithText("Folk").performClick()
        composeRule.onNodeWithText("Clear").performClick()

        assertEquals(
            listOf(
                LibraryAction.SetFavoritesOnly(true),
                LibraryAction.ToggleDecade(Decade.Exact(1990)),
                LibraryAction.ToggleGenre("Folk"),
                LibraryAction.ClearFilters
            ),
            actions
        )
    }

    @Test
    fun `7_5 artists are a list with a round cover and their album count, without the view switch`() {
        val rows = listOf(artistItem("ar-1", "Mira Vale", 4), artistItem("ar-2", "Odalys", 1)).map { it.toRow() }
        show(ready.copy(tab = LibraryTab.Artists, sorts = persistentListOf(LibrarySort.AToZ)), PagingData.from(rows))

        composeRule.onNodeWithText("Artists").assertIsSelected()
        composeRule.onNodeWithText("4 albums").assertIsDisplayed()
        composeRule.onNodeWithText("1 album").assertIsDisplayed()
        composeRule.onNodeWithText("Filters").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show as list").assertDoesNotExist()
        composeRule.onNodeWithText("Mira Vale").performClick()
        composeRule.onAllNodesWithContentDescription("More actions")[1].performClick()
        composeRule.onNodeWithText("Mira Vale").performTouchInput { longClick() }

        assertEquals(listOf("artist:ar-1"), opened)
        assertEquals(listOf(LibraryAction.OpenMenu(rows[1].menu), LibraryAction.OpenMenu(rows[0].menu)), actions)
    }

    @Test
    fun `7_6 playlists show their track count and owner, with no filters`() {
        val rows = listOf(playlistItem("pl-1", "Night Drive", "alice", 12)).map { it.toRow() }
        show(ready.copy(tab = LibraryTab.Playlists, sorts = persistentListOf(LibrarySort.AToZ)), PagingData.from(rows))

        composeRule.onNodeWithText("12 tracks, alice").assertIsDisplayed()
        composeRule.onNodeWithText("Filters").assertDoesNotExist()
        composeRule.onNodeWithText("A-Z").assertIsDisplayed()
        composeRule.onNodeWithText("Night Drive").performClick()

        assertEquals(listOf("playlist:pl-1"), opened)
    }

    @Test
    fun `7_7 tracks show title, artist and duration, a tap does nothing and « … » opens the menu`() {
        val rows = listOf(trackItem("tr-1", favorite = true)).map { it.toRow() }
        show(ready.copy(tab = LibraryTab.Tracks), PagingData.from(rows))

        composeRule.onNodeWithText("Song tr-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mira Vale", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("3:42", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("track-row-content", useUnmergedTree = true).assertHasNoClickAction()
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithTag("track-row-content", useUnmergedTree = true)
            .assert(longClickLabelled("More actions"))
            .performTouchInput { longClick() }

        assertEquals(listOf(LibraryAction.OpenMenu(rows[0].menu), LibraryAction.OpenMenu(rows[0].menu)), actions)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `7_8 an empty library has neither pins nor toolbar`() {
        val tiles = persistentListOf(pin("al-9", name = "Morning Commute").toTile())
        show(ready.copy(emptyLibrary = true, pins = tiles))

        composeRule.onNodeWithText("Empty library").assertIsDisplayed()
        composeRule.onNodeWithText("No music on the server yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").assertIsDisplayed()
        composeRule.onNodeWithText("Pinned").assertDoesNotExist()
        composeRule.onNodeWithTag(LibraryTags.TOOLBAR).assertDoesNotExist()
        composeRule.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun `7_9 offline with a cache the footer counts what the device kept, per tab`() {
        val offline = ready.copy(
            connection = ConnectivityState.NoConnection,
            list = LibraryListUi(ready = true, offlineCount = 4)
        )
        show(offline, PagingData.from(albums))
        composeRule.onNodeWithText("4 albums saved on the device").assertIsDisplayed()

        current.value = offline.copy(tab = LibraryTab.Tracks, list = LibraryListUi(ready = true, offlineCount = 1))
        composeRule.onNodeWithText("1 track saved on the device").assertIsDisplayed()
        current.value = offline.copy(tab = LibraryTab.Artists, list = LibraryListUi(ready = true, offlineCount = 2))
        composeRule.onNodeWithText("2 artists saved on the device").assertIsDisplayed()
        current.value = offline.copy(tab = LibraryTab.Playlists, list = LibraryListUi(ready = true, offlineCount = 3))
        composeRule.onNodeWithText("3 playlists saved on the device").assertIsDisplayed()
    }

    @Test
    fun `no footer online`() {
        show(ready, PagingData.from(albums))

        composeRule.onNodeWithTag(LibraryTags.FOOTER).assertDoesNotExist()
    }

    @Test
    fun `7_10 offline with nothing saved shows No connection with Retry and no toolbar`() {
        val failed =
            LoadStates(
                LoadState.Error(LibraryLoadException(DomainError.NetworkUnavailable)),
                LoadState.NotLoading(false),
                LoadState.NotLoading(false)
            )
        show(ready.copy(connection = ConnectivityState.NoConnection), PagingData.empty(failed))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("Nothing is saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertHasClickAction()
        composeRule.onNodeWithTag(LibraryTags.TOOLBAR).assertDoesNotExist()
        composeRule.onNodeWithTag(LibraryTags.REFRESH_ERROR).assertDoesNotExist()
    }

    @Test
    fun `offline in cache mode with nothing saved shows No connection too`() {
        show(ready.copy(connection = ConnectivityState.NoConnection))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
    }

    @Test
    fun `an unreachable server with nothing saved says so`() {
        val failed =
            LoadStates(
                LoadState.Error(LibraryLoadException(DomainError.Unreachable)),
                LoadState.NotLoading(false),
                LoadState.NotLoading(false)
            )
        show(ready.copy(connection = ConnectivityState.ServerUnreachable), PagingData.empty(failed))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText(
            "The server is not responding and nothing is saved on the device yet."
        ).assertIsDisplayed()
    }

    @Test
    fun `filters that match nothing show No results with Clear filters`() {
        show(ready.copy(filters = LibraryFilters(favoritesOnly = true)))

        composeRule.onNodeWithText("No results").assertIsDisplayed()
        composeRule.onNodeWithTag(LibraryTags.TOOLBAR).assertIsDisplayed()
        composeRule.onNodeWithText("Clear filters").performClick()

        assertEquals(listOf(LibraryAction.ClearFilters), actions)
    }

    @Test
    fun `a filtered list still loading in the background shows skeletons, not No results`() {
        show(
            ready.copy(
                filters = LibraryFilters(favoritesOnly = true),
                list = LibraryListUi(ready = true, loadingBar = true)
            )
        )

        composeRule.onNodeWithText("No results").assertDoesNotExist()
        assertTrue(composeRule.onAllNodesWithTag(LibraryTags.SKELETON).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `the thin bar shows while the list loads in arrival order`() {
        show(ready.copy(list = LibraryListUi(ready = true, loadingBar = true)), PagingData.from(albums))

        composeRule.onNode(hasText("Salt and Copper")).assertIsDisplayed()
        composeRule.onNodeWithTag("loading-bar", useUnmergedTree = true).assertIsDisplayed()

        current.value = ready
        composeRule.onNodeWithTag("loading-bar", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `no bar after a failed load, even while the source is not sorted yet`() {
        val failure = LibraryLoadException(DomainError.ServerError(0))
        val states = LoadStates(LoadState.NotLoading(false), LoadState.NotLoading(true), LoadState.Error(failure))
        show(ready.copy(list = LibraryListUi(ready = true, loadingBar = true)), PagingData.from(albums, states))

        composeRule.onNode(hasText("Salt and Copper")).assertIsDisplayed()
        composeRule.onNodeWithTag("loading-bar", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `the toolbar pills sit 16dp under the chips`() {
        show(ready, PagingData.from(albums))

        val chip = composeRule.onNodeWithText("Albums").fetchSemanticsNode().boundsInRoot
        val pill = composeRule.onAllNodesWithTag("tool-pill")[0].fetchSemanticsNode().boundsInRoot
        val card = composeRule.onNodeWithText("Salt and Copper").fetchSemanticsNode().boundsInRoot
        val density = composeRule.density.density
        // Measured between centres: Robolectric's text metrics make the pills a little taller than their 30dp.
        // Two 48dp touch areas overlapped by 2dp put the 30dp pills 46 - 30 = 16dp apart.
        assertEquals(46f, (pill.center.y - chip.center.y) / density, 0.5f)
        // Under the pills the rows keep their 16dp: 24dp from the pill centre to the row end, plus 7dp.
        assertEquals(31f, (card.top - pill.center.y) / density, 0.5f)
    }

    @Test
    fun `an unfiltered list loaded to its end and empty names its tab, online only`() {
        val playlists = ready.copy(tab = LibraryTab.Playlists, list = LibraryListUi(ready = true, complete = true))
        show(playlists)
        composeRule.onNodeWithText("No playlists").assertIsDisplayed()
        composeRule.onNodeWithTag(LibraryTags.TOOLBAR).assertDoesNotExist()

        current.value = playlists.copy(tab = LibraryTab.Artists)
        composeRule.onNodeWithText("No artists").assertIsDisplayed()
        current.value = playlists.copy(tab = LibraryTab.Tracks)
        composeRule.onNodeWithText("No tracks").assertIsDisplayed()
        current.value = playlists.copy(tab = LibraryTab.Albums)
        composeRule.onNodeWithText("No albums").assertIsDisplayed()

        current.value = playlists.copy(list = LibraryListUi(ready = true, complete = false))
        composeRule.onNodeWithText("No playlists").assertDoesNotExist()
        current.value = playlists.copy(connection = ConnectivityState.ServerUnreachable)
        composeRule.onNodeWithText("No playlists").assertDoesNotExist()
    }

    @Test
    fun `a growing stale key refreshes the list once, and only when no refresh runs`() {
        val sources = Sources(albums).apply { fail = false }
        show(ready, Pager(PagingConfig(pageSize = 10)) { sources.next() }.flow)
        composeRule.onNodeWithText("Salt and Copper").assertIsDisplayed()
        assertEquals(1, sources.created)

        current.value = ready.copy(staleKey = 1)
        composeRule.waitForIdle()
        assertEquals(2, sources.created)

        current.value = ready.copy(staleKey = 1, sort = LibrarySort.Year)
        composeRule.waitForIdle()
        assertEquals(2, sources.created)
    }

    @Test
    fun `a chip selects its tab`() {
        show(ready, PagingData.from(albums))

        composeRule.onNodeWithText("Tracks").performClick()
        composeRule.onNodeWithText("Artists").performClick()

        assertEquals(
            listOf(LibraryAction.SelectTab(LibraryTab.Tracks), LibraryAction.SelectTab(LibraryTab.Artists)),
            actions
        )
    }

    @Test
    fun `the sort pill opens its menu and a choice selects the sort`() {
        show(ready, PagingData.from(albums))

        composeRule.onNodeWithContentDescription("Sort, A-Z").performClick()
        composeRule.onNodeWithText("Sort by").assertIsDisplayed()
        composeRule.onNodeWithText("Recently added").assertIsDisplayed()
        composeRule.onNodeWithText("Year").performClick()

        assertEquals(listOf(LibraryAction.SelectSort(LibrarySort.Year)), actions)
        composeRule.onNodeWithText("Sort by").assertDoesNotExist()
    }

    @Test
    fun `a load failure with rows shows the notification, reported to the view model`() {
        val failure = LibraryLoadException(DomainError.ServerError(0))
        val states = LoadStates(LoadState.NotLoading(false), LoadState.NotLoading(true), LoadState.Error(failure))
        show(ready, PagingData.from(albums, states))
        composeRule.onNodeWithTag(LibraryTags.REFRESH_ERROR).assertDoesNotExist()

        current.value = ready.copy(showRefreshError = true)

        composeRule.onNodeWithTag(LibraryTags.REFRESH_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        assertEquals(listOf(LibraryAction.LoadFailed(failure)), actions)
    }

    @Test
    fun `the item menu words the subtitle of each kind`() {
        val artist = artistItem("ar-1", "Mira Vale", 4).toRow()
        show(ready.copy(menu = artist.menu))
        composeRule.onNodeWithText("4 albums").assertIsDisplayed()

        current.value = ready.copy(menu = playlistItem("pl-1", owner = "alice", songs = 32).toRow().menu)
        composeRule.onNodeWithText("alice, 32 tracks").assertIsDisplayed()

        current.value = ready.copy(menu = pin("ar-2", PinKind.Artist).toTile().menu)
        composeRule.onNodeWithText("Artist").assertIsDisplayed()
    }

    /** A source that fails until told otherwise; [created] counts the sources (one per refresh). */
    private class Sources(private val rows: List<LibraryRowUi>) {
        var created = 0
        var loads = 0
        var fail = true

        fun next(): PagingSource<Int, LibraryRowUi> {
            created++
            return object : PagingSource<Int, LibraryRowUi>() {
                override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LibraryRowUi> {
                    loads++
                    return if (fail) {
                        LoadResult.Error(LibraryLoadException(DomainError.NetworkUnavailable))
                    } else {
                        LoadResult.Page(rows, prevKey = null, nextKey = null)
                    }
                }

                override fun getRefreshKey(state: PagingState<Int, LibraryRowUi>): Int? = null
            }
        }
    }

    @Test
    fun `the connection coming back retries the list where it stopped, without refreshing it`() {
        val sources = Sources(albums)
        show(
            ready.copy(connection = ConnectivityState.NoConnection),
            Pager(PagingConfig(pageSize = 10)) { sources.next() }.flow
        )
        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        assertEquals(1, sources.loads)

        sources.fail = false
        current.value = ready.copy(retryKey = 1)

        composeRule.onNodeWithText("Salt and Copper").assertIsDisplayed()
        assertEquals(2, sources.loads)
        assertEquals(1, sources.created)
    }

    @Test
    fun `a pull refreshes the list from a new source and asks for the genres`() {
        val sources = Sources(albums).apply { fail = false }
        show(ready, Pager(PagingConfig(pageSize = 10)) { sources.next() }.flow)
        composeRule.onNodeWithText("Salt and Copper").assertIsDisplayed()

        composeRule.runOnIdle {
            composeRule.onNodeWithTag(LibraryTags.LIST).fetchSemanticsNode()
                .config[SemanticsActions.CustomActions].first { it.label == "Refresh" }.action()
        }
        composeRule.waitForIdle()

        assertEquals(2, sources.created)
        assertTrue(LibraryAction.Refresh in actions)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `French texts`() {
        val tiles = persistentListOf(pin("al-9").toTile())
        val offline = ready.copy(
            pins = tiles,
            connection = ConnectivityState.NoConnection,
            list = LibraryListUi(ready = true, offlineCount = 4)
        )
        show(offline, PagingData.from(albums))

        composeRule.onNodeWithText("Bibliothèque").assertIsDisplayed()
        composeRule.onNodeWithText("Épinglés").assertIsDisplayed()
        composeRule.onNodeWithText("Artistes").assertIsDisplayed()
        composeRule.onNodeWithText("Titres").assertIsDisplayed()
        composeRule.onNodeWithText("Filtres").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Afficher en liste").assertIsDisplayed()
        composeRule.onNodeWithText("4 albums enregistrés sur l'appareil").assertIsDisplayed()

        current.value = ready.copy(
            filters = LibraryFilters(genres = setOf("Jazz")),
            sheet = LibraryFilterSheetUi(decades = Decade.Choices.map { LibraryChoice(it, false) }.toImmutableList())
        )
        composeRule.onNodeWithText("Filtres").performClick()
        composeRule.onNodeWithText("Favoris seulement").assertIsDisplayed()
        composeRule.onNodeWithText("2020 et après").assertIsDisplayed()
        composeRule.onNodeWithText("Avant 2000").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `French empty states`() {
        show(ready.copy(filters = LibraryFilters(favoritesOnly = true)))
        composeRule.onNodeWithText("Aucun résultat").assertIsDisplayed()
        composeRule.onNodeWithText("Effacer les filtres").assertIsDisplayed()

        current.value = ready.copy(emptyLibrary = true)
        composeRule.onNodeWithText("Bibliothèque vide").assertIsDisplayed()
        composeRule.onNodeWithText("Aucune musique sur le serveur pour l'instant.").assertIsDisplayed()

        current.value = ready.copy(connection = ConnectivityState.NoConnection)
        composeRule.onNodeWithText("Pas de connexion").assertIsDisplayed()
        composeRule.onNodeWithText("Rien n'est encore enregistré sur l'appareil.").assertIsDisplayed()

        current.value = ready.copy(tab = LibraryTab.Playlists, list = LibraryListUi(ready = true, complete = true))
        composeRule.onNodeWithText("Aucune playlist").assertIsDisplayed()
    }
}
