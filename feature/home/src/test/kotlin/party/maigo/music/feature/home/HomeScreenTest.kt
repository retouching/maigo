package party.maigo.music.feature.home

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.MaigoSizes
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.MenuTarget

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h2000dp")
class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<HomeAction>()
    private var settings = 0
    private var favorites = 0
    private val albums = mutableListOf<String>()
    private val artists = mutableListOf<String>()
    private val libraries = mutableListOf<Pair<String?, Decade?>>()

    private fun album(id: String, kind: String) = HomeAlbumUi(
        key = "$kind-$id",
        title = "Album $id",
        subtitle = "Artist $id",
        cover = CoverArt("srv", "cv-$id"),
        placeholder = coverPlaceholderFor("cv-$id"),
        menu = MenuTarget.Album(id, "Album $id", "Artist $id", null, CoverArt("srv", "cv-$id"), false, false)
    )

    private fun artist(id: String) = HomeArtistUi(
        key = "artist-$id",
        name = "Artist $id",
        cover = null,
        placeholder = coverPlaceholderFor(id),
        menu = MenuTarget.Artist(id, "Artist $id", 0, null, favorite = false, pinned = false)
    )

    private fun decades() = persistentListOf(
        HomeDecadeUi("decade-2020", 2020, Decade.From2020, coverPlaceholderFor("decade-2020")),
        HomeDecadeUi("decade-2010", 2010, Decade.Y2010s, coverPlaceholderFor("decade-2010")),
        HomeDecadeUi("decade-2000", 2000, Decade.Y2000s, coverPlaceholderFor("decade-2000")),
        HomeDecadeUi("decade-1990", 1990, Decade.Exact(1990), coverPlaceholderFor("decade-1990"))
    )

    private fun trackTile(id: String, subtitle: String? = "Artist $id") = HomeTileUi.Track(
        key = "tile-track-$id",
        title = "Track $id",
        subtitle = subtitle,
        cover = CoverArt("srv", "cv-$id"),
        placeholder = coverPlaceholderFor("cv-$id"),
        menu = MenuTarget.Track(
            id = id,
            title = "Track $id",
            artists = listOf(ArtistLink("ar-$id", ArtistRole.ARTIST)),
            albumId = "al-$id",
            cover = CoverArt("srv", "cv-$id"),
            favorite = false
        ),
        menuArtists = persistentListOf(MaigoMenuArtist("ar-$id", "Artist $id"))
    )

    private fun loaded(latest: Boolean = true, random: Boolean = true) = HomeUiContent.Loaded(
        tileRows = persistentListOf(
            persistentListOf(HomeTileUi.Favorites, trackTile("t1")),
            persistentListOf(trackTile("t2"))
        ),
        recent = listOf(album("r1", "recent"), album("r2", "recent")).toImmutableList(),
        latest = if (latest) listOf(album("f1", "latest")).toImmutableList() else persistentListOf(),
        newest = listOf(album("n1", "newest")).toImmutableList(),
        random = if (random) listOf(album("x1", "random")).toImmutableList() else persistentListOf(),
        artists = persistentListOf(artist("ar1"), artist("ar2")),
        decades = decades(),
        genreRows = persistentListOf(
            HomeGenreRowUi("Jazz", persistentListOf(album("j1", "genre-Jazz"))),
            HomeGenreRowUi("Rock", persistentListOf(album("k1", "genre-Rock")))
        )
    )

    private fun newAccount() = HomeUiContent.Loaded(
        tileRows = persistentListOf(
            persistentListOf(trackTile("t1"), trackTile("t2")),
            persistentListOf(trackTile("t3"))
        ),
        recent = persistentListOf(),
        latest = persistentListOf(),
        newest = listOf(album("n1", "newest")).toImmutableList(),
        random = listOf(album("x1", "random")).toImmutableList(),
        artists = persistentListOf(),
        decades = persistentListOf(),
        genreRows = persistentListOf()
    )

    private val sections =
        listOf("Recent", "Latest from most played artists", "New albums", "Random", "By decade", "Jazz", "Rock")

    private lateinit var shown: MutableState<HomeUiState>

    private fun update(state: HomeUiState) {
        shown.value = state
        composeRule.waitForIdle()
    }

    private fun show(state: HomeUiState) {
        shown = mutableStateOf(state)
        composeRule.setContent {
            MaigoTheme {
                HomeScreen(
                    state = shown.value,
                    onAction = { actions += it },
                    onOpenSettings = { settings++ },
                    onOpenFavorites = { favorites++ },
                    onOpenAlbum = { albums += it },
                    onOpenArtist = { artists += it },
                    onOpenLibrary = { genre, decade -> libraries += genre to decade }
                )
            }
        }
    }

    private fun state(content: HomeUiContent, greeting: HomeGreeting = HomeGreeting.Evening) =
        HomeUiState(greeting, "alice", content, isRefreshing = false, showRefreshError = false)

    @Test
    fun `loaded home shows the greeting, chips, tiles and every section, without a bottom bar`() {
        show(state(loaded()))

        composeRule.onNodeWithText("Good evening alice").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsSelected()
        composeRule.onNodeWithText("Albums").assertIsDisplayed()
        listOf("Favorites", "Track t1", "Artist t1", "Track t2").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        sections.forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeRule.onAllNodesWithText("Artists").assertCountEquals(2)
        composeRule.onNodeWithText("Album r1").assertIsDisplayed()
        composeRule.onNodeWithText("Artist n1").assertIsDisplayed()
        composeRule.onNodeWithText("Artist ar1").assertIsDisplayed()
        composeRule.onNodeWithText("The 2020s").assertIsDisplayed()
        composeRule.onAllNodesWithText("See all").assertCountEquals(2)
        composeRule.onNodeWithText("Home").assertDoesNotExist()
    }

    @Test
    fun `the sections follow the mockup order`() {
        show(state(loaded()))

        val tops = sections.map { composeRule.onNodeWithText(it).getUnclippedBoundsInRoot().top.value }
        assertEquals(tops.sorted(), tops)
        val artists = composeRule.onNodeWithTag(HomeTags.ARTISTS_SECTION).getUnclippedBoundsInRoot().top.value
        assertTrue(tops[3] < artists && artists < tops[4])
        val tile = composeRule.onNodeWithTag("tile-track-t1").getUnclippedBoundsInRoot().top.value
        assertTrue(tile < tops[0])
    }

    @Test
    fun `an empty section has no title and no row`() {
        show(state(loaded(latest = false, random = false)))

        composeRule.onNodeWithText("Latest from most played artists").assertDoesNotExist()
        composeRule.onNodeWithText("Random").assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertIsDisplayed()
        composeRule.onNodeWithText("New albums").assertIsDisplayed()
    }

    @Test
    fun `the settings gear is 22dp in a 48dp area, described as settings and opens them`() {
        show(state(loaded()))

        val gear = composeRule.onNodeWithContentDescription("Settings")
        gear.assertIsDisplayed().performClick()
        assertEquals(1, settings)
        val bounds = gear.getUnclippedBoundsInRoot()
        assertEquals(48f, (bounds.right - bounds.left).value, 0.5f)
        assertEquals(48f, (bounds.bottom - bounds.top).value, 0.5f)
        assertEquals(22f, MaigoSizes().topBarIcon.value, 0f)
    }

    @Test
    fun `the gear sits at the right end, centered on the title, and the title stops before it`() {
        show(state(loaded()).copy(username = "A very long account name that cannot fit on one line at all"))

        val gear = composeRule.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("Good evening", substring = true).getUnclippedBoundsInRoot()
        assertTrue(title.right <= gear.left)
        assertEquals(((title.top + title.bottom) / 2).value, ((gear.top + gear.bottom) / 2).value, 1f)
        assertEquals(360f - 5f, gear.right.value, 0.5f)
    }

    @Test
    fun `the gear does not move when the notification shows`() {
        show(state(loaded()))
        val before = composeRule.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        val greetingBefore = composeRule.onNodeWithText("Good evening alice").getUnclippedBoundsInRoot()
        update(state(loaded()).copy(showRefreshError = true))

        assertEquals(before, composeRule.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot())
        assertEquals(greetingBefore, composeRule.onNodeWithText("Good evening alice").getUnclippedBoundsInRoot())
    }

    /**
     * The 30dp pill of the first chip, rebuilt from the chip's center: Robolectric's fallback font makes the chip
     * taller than 30dp, which a real font never does.
     */
    private fun firstChipBounds(): DpRect {
        val node = composeRule
            .onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))[0]
            .getUnclippedBoundsInRoot()
        val half = MaigoSizes().chipHeight / 2
        val center = (node.top + node.bottom) / 2
        return DpRect(node.left, center - half, node.right, center + half)
    }

    @Test
    fun `the chips sit under the 48dp title row, about 16dp under the title text`() {
        show(state(loaded()))

        val gear = composeRule.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("Good evening alice").getUnclippedBoundsInRoot()
        val chip = firstChipBounds()
        assertTrue(chip.top >= gear.bottom)
        assertEquals(16f, (chip.top - title.bottom).value, 1.5f)
    }

    @Test
    fun `the chips are 16dp above the tiles`() {
        show(state(loaded()))

        val chip = firstChipBounds()
        val tile = composeRule.onNodeWithTag("tile-track-t1").getUnclippedBoundsInRoot()
        assertEquals(16f, (tile.top - chip.bottom).value, 0.5f)
    }

    @Test
    fun `the chips are 16dp above the loading skeletons`() {
        show(state(HomeUiContent.Loading))

        val chip = firstChipBounds()
        val skeleton = composeRule.onAllNodesWithTag(HomeTags.SKELETON_TILE)[0].getUnclippedBoundsInRoot()
        assertEquals(16f, (skeleton.top - chip.bottom).value, 0.5f)
    }

    @Test
    fun `no greeting is shown until the name is known`() {
        show(state(loaded()).copy(username = ""))

        composeRule.onNodeWithText("Good evening", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertIsDisplayed()
    }

    private fun assertGreeting(greeting: HomeGreeting, expected: String) {
        show(state(loaded(), greeting = greeting))

        composeRule.onNodeWithText("$expected alice").assertIsDisplayed()
    }

    @Test
    fun `english morning greeting reads good morning`() {
        assertGreeting(HomeGreeting.Morning, "Good morning")
    }

    @Test
    fun `english afternoon greeting reads good afternoon`() {
        assertGreeting(HomeGreeting.Afternoon, "Good afternoon")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french afternoon greeting reads bonjour`() {
        assertGreeting(HomeGreeting.Afternoon, "Bonjour")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french morning greeting reads bonjour`() {
        assertGreeting(HomeGreeting.Morning, "Bonjour")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `french evening greeting reads bonsoir`() {
        assertGreeting(HomeGreeting.Evening, "Bonsoir")
    }

    @Test
    fun `loading shows the favorites tile and seven skeleton tiles, no data`() {
        show(state(HomeUiContent.Loading))

        composeRule.onAllNodesWithTag(HomeTags.SKELETON_TILE).assertCountEquals(7)
        composeRule.onNodeWithText("Favorites").assertIsDisplayed()
        composeRule.onNodeWithTag("tile-favorites").performClick()
        assertEquals(1, favorites)
        composeRule.onNodeWithText("Recent").assertDoesNotExist()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
    }

    @Test
    fun `refreshing keeps the content in place`() {
        show(state(loaded()).copy(isRefreshing = true))

        composeRule.onNodeWithText("Favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Album r1").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
    }

    @Test
    fun `server unreachable empty shows its text with a retry that sends the action`() {
        show(state(HomeUiContent.ServerUnreachableEmpty))

        composeRule.onNodeWithText("Server unreachable").assertIsDisplayed()
        composeRule.onNodeWithText("The server is not responding and nothing is saved on the device yet.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `offline empty shows its text with a retry that sends the action`() {
        show(state(HomeUiContent.NoConnectionEmpty))

        composeRule.onNodeWithText("No connection").assertIsDisplayed()
        composeRule.onNodeWithText("Nothing is saved on the device yet.").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `the refresh error is a notification with retry and a cross that closes it`() {
        show(state(loaded()).copy(showRefreshError = true))

        composeRule.onNodeWithText("Refresh failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithContentDescription("Close").performClick()

        assertEquals(listOf(HomeAction.Retry, HomeAction.DismissError), actions)
    }

    @Test
    fun `the notification covers the top of the screen and takes no room in the list`() {
        show(state(loaded()))
        val chipBefore = firstChipBounds()
        val tileBefore = composeRule.onNodeWithTag("tile-track-t1").getUnclippedBoundsInRoot()
        update(state(loaded()).copy(showRefreshError = true))

        val notification = composeRule.onNodeWithTag(HomeTags.REFRESH_ERROR).getUnclippedBoundsInRoot()
        assertEquals(0f, notification.top.value, 0.5f)
        assertEquals(chipBefore, firstChipBounds())
        assertEquals(tileBefore, composeRule.onNodeWithTag("tile-track-t1").getUnclippedBoundsInRoot())
    }

    @Test
    fun `the notification closes by itself after six seconds`() {
        composeRule.mainClock.autoAdvance = false
        show(state(loaded()).copy(showRefreshError = true))
        composeRule.mainClock.advanceTimeBy(5_500)
        assertTrue(actions.isEmpty())

        composeRule.mainClock.advanceTimeBy(1_000)

        assertEquals(listOf<HomeAction>(HomeAction.DismissError), actions)
    }

    @Test
    fun `refresh error notification is absent when the flag is off`() {
        show(state(loaded()))

        composeRule.onNodeWithTag(HomeTags.REFRESH_ERROR).assertDoesNotExist()
        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun `empty library shows its title and sentence`() {
        show(state(HomeUiContent.EmptyLibrary))

        composeRule.onNodeWithText("Empty library").assertIsDisplayed()
        composeRule.onNodeWithText("No music on the server yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun `load failed shows the failure title with a retry`() {
        show(state(HomeUiContent.LoadFailed))

        composeRule.onNodeWithText("Loading failed").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh failed").assertDoesNotExist()
        composeRule.onNodeWithText("No connection").assertDoesNotExist()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.Retry), actions)
    }

    @Test
    fun `loading is announced politely as loading`() {
        show(state(HomeUiContent.Loading))

        val list = composeRule.onNode(hasContentDescription("Loading"))
        list.assertExists()
        assertEquals(
            androidx.compose.ui.semantics.LiveRegionMode.Polite,
            list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion)
        )
    }

    @Test
    fun `the list offers a refresh accessibility action`() {
        show(state(loaded()))

        val node = composeRule.onNode(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        )
        val action = node.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals("Refresh", action.label)
        composeRule.runOnUiThread { action.action() }

        assertEquals(listOf<HomeAction>(HomeAction.Refresh), actions)
    }

    @Test
    fun `each chip sends its filter and the selected one follows the state`() {
        show(state(loaded()).copy(filter = HomeFilter.Albums))

        composeRule.onNodeWithText("Albums").assertIsSelected()
        composeRule.onNodeWithText("All").assertIsNotSelected()
        composeRule.onNodeWithText("All").performClick()
        composeRule.onNodeWithText("Albums").performClick()
        composeRule.onAllNodesWithText("Artists")[0].performClick()

        assertEquals(
            listOf(
                HomeAction.SelectFilter(HomeFilter.All),
                HomeAction.SelectFilter(HomeFilter.Albums),
                HomeAction.SelectFilter(HomeFilter.Artists)
            ),
            actions
        )
    }

    @Test
    fun `a chip that is not in the state filters is not shown`() {
        show(state(loaded()).copy(filters = persistentListOf(HomeFilter.All, HomeFilter.Albums)))

        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").assertIsDisplayed()
        composeRule.onAllNodesWithText("Artists").assertCountEquals(1)
    }

    @Test
    fun `the favorites tile and the cards open their page with the right identifier`() {
        show(state(loaded()))

        composeRule.onNodeWithTag("tile-favorites").performClick()
        composeRule.onNodeWithTag("recent-r2").performClick()
        composeRule.onNodeWithTag("latest-f1").performClick()
        composeRule.onNodeWithTag("newest-n1").performClick()
        composeRule.onNodeWithTag("random-x1").performClick()
        composeRule.onNodeWithTag("genre-Jazz-j1").performClick()
        composeRule.onNodeWithTag("artist-ar2").performClick()

        assertEquals(1, favorites)
        assertEquals(listOf("r2", "f1", "n1", "x1", "j1"), albums)
        assertEquals(listOf("ar2"), artists)
        assertTrue(libraries.isEmpty())
    }

    @Test
    @Config(qualifiers = "en-w700dp-h2000dp")
    fun `a decade card opens the library on its decade`() {
        show(state(loaded()))

        composeRule.onNodeWithTag("decade-2020").performClick()
        composeRule.onNodeWithTag("decade-1990").performClick()

        assertEquals(listOf<Pair<String?, Decade?>>(null to Decade.From2020, null to Decade.Exact(1990)), libraries)
    }

    @Test
    fun `see all opens the library on the genre of its row`() {
        show(state(loaded()))

        composeRule.onAllNodesWithText("See all")[1].performClick()
        composeRule.onAllNodesWithText("See all")[0].performClick()

        assertEquals(listOf<Pair<String?, Decade?>>("Rock" to null, "Jazz" to null), libraries)
    }

    @Test
    fun `see all has a 48dp touch area`() {
        show(state(loaded()))

        composeRule.onAllNodesWithText("See all")[0].assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun `new account shows tracks in the grid, without favorites tile or category tiles`() {
        show(state(newAccount()))

        listOf("tile-track-t1", "tile-track-t2", "tile-track-t3").forEach {
            composeRule.onNodeWithTag(it).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Favorites").assertDoesNotExist()
        composeRule.onNodeWithText("Recent").assertDoesNotExist()
        composeRule.onNodeWithText("New albums").assertIsDisplayed()
    }

    @Test
    fun `a track tile shows its title in bold and its artists under it, and a tap does nothing`() {
        show(state(loaded()))

        val title = composeRule.onNodeWithText("Track t1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val subtitle = composeRule.onNodeWithText("Artist t1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(title.left.value, subtitle.left.value, 0.5f)
        assertTrue(subtitle.top > title.top)

        composeRule.onNodeWithTag("tile-track-t1").performClick()

        assertTrue(albums.isEmpty() && artists.isEmpty() && actions.isEmpty())
        assertEquals(0, favorites)
    }

    @Test
    fun `a track tile without artists shows its title alone`() {
        show(state(newAccount().copy(tileRows = persistentListOf(persistentListOf(trackTile("t9", subtitle = null))))))

        composeRule.onNodeWithText("Track t9").assertIsDisplayed()
        composeRule.onNodeWithText("Artist t9").assertDoesNotExist()
    }

    @Test
    fun `a long press on a track tile opens its menu with the artists text and the artist to open`() {
        show(state(loaded()))

        composeRule.onNodeWithTag("tile-track-t2").performTouchInput { longClick() }

        val tile = trackTile("t2")
        assertEquals(listOf<HomeAction>(HomeAction.OpenMenu(tile.menu, "Artist t2", tile.menuArtists)), actions)
    }

    @Test
    fun `the menu of a track without a known artist has no go to artist`() {
        val tile = trackTile("t1").copy(menuArtists = persistentListOf())
        show(state(loaded()).copy(menu = HomeMenuUi(tile.menu, "Artist t1", tile.menuArtists)))

        composeRule.onNodeWithText("Add to favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Go to artist").assertDoesNotExist()
    }

    @Test
    fun `the menu of a track names its artists, offers favorite and go to album and go to artist`() {
        val tile = trackTile("t1")
        show(state(loaded()).copy(menu = HomeMenuUi(tile.menu, "Artist t1", tile.menuArtists)))

        composeRule.onNodeWithText("Add to favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Go to album").performClick()
        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(listOf("al-t1"), albums)
        assertEquals(listOf("ar-t1"), artists)
        assertEquals(listOf<HomeAction>(HomeAction.CloseMenu, HomeAction.CloseMenu), actions)
    }

    @Test
    fun `a long press on an album card opens its menu`() {
        show(state(loaded()))

        composeRule.onNodeWithTag("recent-r1").performTouchInput { longClick() }

        assertEquals(listOf<HomeAction>(HomeAction.OpenMenu(album("r1", "recent").menu)), actions)
        assertTrue(albums.isEmpty())
    }

    @Test
    fun `a long press on an artist card opens its menu`() {
        show(state(loaded()))

        composeRule.onNodeWithTag("artist-ar1").performTouchInput { longClick() }

        assertEquals(listOf<HomeAction>(HomeAction.OpenMenu(artist("ar1").menu)), actions)
    }

    @Test
    fun `the long press is exposed as an accessibility action named more actions`() {
        show(state(loaded()))

        listOf("recent-r1", "artist-ar1", "tile-track-t1").forEach { tag ->
            val config = composeRule.onNodeWithTag(tag).fetchSemanticsNode().config
            assertEquals("More actions", config[SemanticsActions.OnLongClick].label)
        }
        composeRule.onNodeWithTag("tile-track-t1").assertHasNoClickAction()
        val track = composeRule.onNodeWithTag("tile-track-t1").fetchSemanticsNode().config
        assertNull(track.getOrNull(SemanticsProperties.Role))
    }

    @Test
    fun `favorites and decade have no menu`() {
        show(state(loaded()))

        listOf("tile-favorites", "decade-2020").forEach { tag ->
            composeRule.onNodeWithTag(tag).performTouchInput { longClick() }
        }

        assertTrue(actions.isEmpty())
    }

    @Test
    fun `the open menu shows the item and its entries and sends the actions`() {
        val target = MenuTarget.Album("r1", "Album r1", "Artist r1", null, null, favorite = false, pinned = false)
        show(state(loaded()).copy(menu = HomeMenuUi(target)))

        composeRule.onNodeWithText("Add to favorites").performClick()
        composeRule.onNodeWithText("Pin").performClick()

        composeRule.onAllNodesWithText("Album r1")[0].assertExists()
        assertEquals(listOf<HomeAction>(HomeAction.ToggleFavorite, HomeAction.TogglePin), actions)
    }

    @Test
    fun `go to artist opens the artist page and closes the menu once`() {
        val target = MenuTarget.Album("r1", "Album r1", "Artist r1", "ar9", null, favorite = false, pinned = false)
        show(state(loaded()).copy(menu = HomeMenuUi(target)))

        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(listOf<HomeAction>(HomeAction.CloseMenu), actions)
        assertEquals(listOf("ar9"), artists)
    }

    @Test
    fun `a long press on an album tile opens a menu that offers go to artist`() {
        val menu = MenuTarget.Album("a1", "Album tile", "", "ar5", null, favorite = false, pinned = false)
        show(state(loaded()).copy(menu = HomeMenuUi(menu)))

        composeRule.onNodeWithText("Go to artist").performClick()

        assertEquals(listOf("ar5"), artists)
    }

    @Test
    fun `an album menu without a known artist has no go to artist`() {
        show(state(loaded()).copy(menu = HomeMenuUi(album("r1", "recent").menu)))

        composeRule.onNodeWithText("Add to favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Go to artist").assertDoesNotExist()
    }

    @Test
    fun `the menu of an artist is worded artist and has no go to entry`() {
        show(state(loaded()).copy(menu = HomeMenuUi(artist("ar1").menu)))

        composeRule.onNodeWithText("Artist").assertIsDisplayed()
        composeRule.onNodeWithText("Go to album").assertDoesNotExist()
    }

    @Test
    fun `no menu is shown without a target`() {
        show(state(loaded()))

        composeRule.onNodeWithText("Add to favorites").assertDoesNotExist()
        composeRule.onNodeWithText("Pin").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp")
    fun `texts exist in French`() {
        show(state(loaded()).copy(showRefreshError = true))

        composeRule.onNodeWithText("Bonsoir alice").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Réglages").assertIsDisplayed()
        composeRule.onNodeWithText("Favoris").assertIsDisplayed()
        composeRule.onNodeWithText("Dernières sorties des artistes les plus écoutés").assertIsDisplayed()
        composeRule.onNodeWithText("Nouveaux albums").assertIsDisplayed()
        composeRule.onNodeWithText("Au hasard").assertIsDisplayed()
        composeRule.onNodeWithText("Par décennie").assertIsDisplayed()
        composeRule.onNodeWithText("Années 2020").assertIsDisplayed()
        composeRule.onAllNodesWithText("Tout voir").assertCountEquals(2)
        composeRule.onAllNodesWithText("Artistes").assertCountEquals(2)
        composeRule.onNodeWithText("Actualisation impossible").assertIsDisplayed()
        composeRule.onNodeWithText("Accueil").assertDoesNotExist()
    }
}
