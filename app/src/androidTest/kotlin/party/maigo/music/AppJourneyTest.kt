package party.maigo.music

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.RuleChain
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.di.ControllableConnectivityMonitor
import party.maigo.music.di.TestPreferencesModule.PREFS_DIR
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.navigation.ShellTags

/**
 * The frame of the navigation, search and library journeys: the real Hilt graph, a [FakeOpenSubsonicServer] for the
 * server and a [ControllableConnectivityMonitor] for the network. The saved server is seeded through the repository,
 * so each journey opens straight on the home. Nodes are found by test tag or by the text of the string resources,
 * and every wait is a `waitUntil`, never a sleep. A journey that needs another server state sets it on [fake] before
 * [launch].
 */
@OptIn(ExperimentalTestApi::class)
abstract class AppJourneyTest {
    private val hiltRule = HiltAndroidRule(this)
    protected val composeRule = createEmptyComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(hiltRule)
        .around(InjectAndCloseDatabaseRule(hiltRule) { holder })
        .around(composeRule)

    @Inject
    lateinit var holder: MaigoDatabaseHolder

    @Inject
    lateinit var servers: ServerRepository

    @Inject
    lateinit var connectivity: ControllableConnectivityMonitor

    protected val fake = FakeOpenSubsonicServer()
    private var scenario: ActivityScenario<MainActivity>? = null
    protected val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Before
    fun seedServer() {
        fake.start()
        signIn()
    }

    private fun signIn() {
        val validated = runBlocking {
            servers.validate(fake.baseUrl, FakeOpenSubsonicServer.USERNAME, FakeOpenSubsonicServer.PASSWORD)
        }
        val added = runBlocking { servers.addServer((validated as AppResult.Success).value, "Navidrome") }
        assertTrue("the server was not saved: $added", added is AppResult.Success)
    }

    /** Signs the seeded server out and signs in again with the fake announcing [type], before [launch]. */
    protected fun signInAgainAs(type: String) {
        val current = runBlocking { servers.observeCurrentServer().first { it is ServerState.Present } }
            as ServerState.Present
        runBlocking { servers.signOut(current.server.id) }
        fake.serverType = type
        signIn()
    }

    @After
    fun closeServer() {
        scenario?.close()
        fake.close()
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, PREFS_DIR)
            .deleteRecursively()
    }

    protected fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** The system Back, through the activity's dispatcher. */
    protected fun pressSystemBack() {
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    protected fun text(id: Int): String = resources.getString(id)

    protected fun text(id: Int, vararg args: Any): String = resources.getString(id, *args)

    protected fun plural(id: Int, count: Int): String = resources.getQuantityString(id, count, count)

    protected fun inTag(tag: String) = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

    protected fun tagStartsWith(prefix: String) = SemanticsMatcher("test tag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    /** The scrollable list of the home: the only node that offers the refresh action. */
    protected val homeList = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)

    protected fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntilAtLeastOneExists(matcher, TIMEOUT_MILLIS)
    }

    protected fun waitForTag(tag: String) = waitFor(hasTestTag(tag))

    protected fun waitForText(value: String) = waitFor(hasText(value))

    protected fun waitUntilGone(matcher: SemanticsMatcher) {
        composeRule.waitUntilDoesNotExist(matcher, TIMEOUT_MILLIS)
    }

    protected fun exists(matcher: SemanticsMatcher) = composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    /**
     * A tag inside a row or a button that merges its children: only the unmerged tree still has it (the clock badge
     * of a heart, for instance).
     */
    protected fun existsUnmerged(tag: String) = composeRule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)
        .fetchSemanticsNodes().isNotEmpty()

    protected fun waitForUnmerged(tag: String) = waitUntilTrue { existsUnmerged(tag) }

    protected fun waitUntilGoneUnmerged(tag: String) = waitUntilTrue { !existsUnmerged(tag) }

    protected fun waitUntilTrue(condition: () -> Boolean) {
        composeRule.waitUntil(TIMEOUT_MILLIS, condition)
    }

    /** A tab of the bottom bar, found by its label. */
    protected fun tab(label: Int) = hasText(text(label)) and hasAnyAncestor(hasTestTag(ShellTags.BOTTOM_BAR))

    protected fun openTab(label: Int) {
        composeRule.onNode(tab(label)).performClick()
    }

    protected fun waitForSelectedTab(label: Int) = waitFor(tab(label) and isSelected())

    /** The back arrow of a detail page or of the settings. */
    protected fun back() {
        composeRule.onNode(hasContentDescription(text(DesignR.string.maigo_back))).performClick()
    }

    /** The home is shown: opens the album page of [albumId] from its card of the Recent row and waits for [title]. */
    protected fun openAlbum(albumId: String, title: String) {
        waitForTag(recent(albumId))
        composeRule.onNodeWithTag(recent(albumId)).performClick()
        waitForTag(DetailTags.LIST)
        waitForText(title)
    }

    /** The number of rows of a table of the database, read through the holder (the database may be rebuilt). */
    protected fun count(table: String): Int = holder.database.openHelper.readableDatabase
        .query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    /** The texts of the node tagged [tag], merged as a screen reader reads them. */
    protected fun textsOf(tag: String): List<String> = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    /** Waits [millis] for [matcher] to appear and fails when it does: the one bounded wait for an absence. */
    protected fun assertStaysAbsent(matcher: SemanticsMatcher, millis: Long = ABSENCE_MILLIS) {
        val appeared = try {
            composeRule.waitUntil(millis) { exists(matcher) }
            true
        } catch (_: ComposeTimeoutException) {
            false
        }
        assertTrue("a node that should stay absent appeared", !appeared)
    }

    /** A pull gesture on [list], again until [expected] shows: a pull made while a refresh runs is ignored. */
    protected fun pullUntil(list: SemanticsMatcher, expected: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            if (!exists(expected)) composeRule.onNode(list).performTouchInput { swipeDown() }
            composeRule.waitForIdle()
            exists(expected)
        }
    }

    protected fun SemanticsNodeInteractionCollection.firstNode(): SemanticsNodeInteraction = onFirst()

    protected fun SemanticsNodeInteraction.longPress() = performTouchInput { longClick() }

    /** Scrolls the lazy list [list] until [target] is composed. */
    protected fun scrollTo(list: SemanticsMatcher, target: SemanticsMatcher) {
        composeRule.onNode(list).performScrollToNode(target)
        waitFor(target)
    }

    /** The text field of the screen (the only one: the search field). */
    protected fun textField() = composeRule.onNode(hasSetTextAction())

    /** Closes the open bottom sheet: the panel covers the middle of the veil, a tap near its corner reaches it. */
    protected fun closeSheet() {
        composeRule.onNodeWithTag(SHEET_SCRIM).performTouchInput { click(Offset(CORNER, CORNER)) }
    }

    protected companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val CORNER = 20f
        const val ABSENCE_MILLIS = 3_000L

        // Tags internal to the design system (a rename there breaks the journeys here, in this one place).
        const val TRACK_ROW = "track-row"
        const val LIST_ROW = "list-row"
        const val SHEET_SCRIM = "sheet-scrim"
        const val TRACK_BADGE = "track-heart-badge"
        const val ACTION_BADGE = "action-heart-badge"

        // Dynamic keys of the home and the library, built from catalog ids (no `*Tags` constant exists for them).
        const val TILE_FAVORITES = "tile-favorites"
        const val TILE_TRACK_PREFIX = "tile-track-"
        fun tile(trackId: String) = "$TILE_TRACK_PREFIX$trackId"
        fun recent(albumId: String) = "recent-$albumId"
        fun artistCard(artistId: String) = "artist-$artistId"
        fun decade(year: Int) = "decade-$year"
        fun pin(albumId: String) = "pin-album-$albumId"
    }
}
