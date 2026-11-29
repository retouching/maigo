package party.maigo.music

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import party.maigo.music.connectivity.ConnectivityTags
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.di.ControllableConnectivityMonitor
import party.maigo.music.feature.home.HomeTags
import party.maigo.music.feature.home.R as HomeR
import party.maigo.music.feature.server.AddServerTags
import party.maigo.music.feature.server.R as ServerR

/**
 * End-to-end journeys of the home and of the connectivity banner, on the real Hilt graph. A [FakeOpenSubsonicServer]
 * stands in for the server and a [ControllableConnectivityMonitor] for the system network, so every state is
 * reproduced without a real server or network. The saved server is seeded through the repository, so each journey
 * opens straight on the home. Nodes are found by test tag (the banner, the empty states) and their text is asserted
 * from the string resources, so the tests follow the device language and the banner is told from the empty state
 * of the same text.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class HomeConnectivityJourneyTest {
    private val hiltRule = HiltAndroidRule(this)
    private val composeRule = createEmptyComposeRule()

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

    private val fake = FakeOpenSubsonicServer()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Before
    fun setUp() {
        fake.start()
        val validated =
            runBlocking {
                servers.validate(fake.baseUrl, FakeOpenSubsonicServer.USERNAME, FakeOpenSubsonicServer.PASSWORD)
            }
        val added = runBlocking {
            servers.addServer((validated as AppResult.Success).value, "Navidrome")
        }
        assertTrue("the server was not saved: $added", added is AppResult.Success)
    }

    @After
    fun tearDown() {
        scenario?.close()
        fake.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun text(id: Int) = resources.getString(id)

    private fun inTag(tag: String) = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

    /** The banner strip showing the text [id]. */
    private fun banner(id: Int) = hasText(text(id)) and inTag(ConnectivityTags.BANNER)

    /** The empty state of the home showing the text [id]. */
    private fun emptyState(id: Int) = hasText(text(id)) and inTag(HomeTags.EMPTY_STATE)

    private fun waitForBanner(id: Int) = composeRule.waitUntilExactlyOneExists(banner(id), TIMEOUT_MILLIS)

    private fun waitForEmptyState(id: Int) = composeRule.waitUntilExactlyOneExists(emptyState(id), TIMEOUT_MILLIS)

    private fun waitForNoBanner() {
        composeRule.waitUntil(TIMEOUT_MILLIS) { BANNERS.none { composeRule.onAllNodes(banner(it)).isNotEmpty() } }
    }

    private fun waitForHome() {
        composeRule.waitUntilExactlyOneExists(hasTestTag(FakeOpenSubsonicServer.TRACK_TILE_TAG), TIMEOUT_MILLIS)
    }

    /**
     * A real pull gesture on the list, the only node of the home that offers the refresh action. A pull while a
     * refresh runs is ignored, so it is repeated until [expected] shows.
     */
    private fun pullUntil(expected: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
                .performTouchInput { swipeDown() }
            composeRule.waitForIdle()
            composeRule.onAllNodes(expected).isNotEmpty()
        }
    }

    private fun SemanticsNodeInteractionCollection.isNotEmpty() = fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aLoadedHomeShowsNoBanner() {
        launch()

        waitForHome()
        composeRule.onNodeWithTag(FakeOpenSubsonicServer.TRACK_TILE_TAG).assertIsDisplayed()
        assertNoBanner()
        composeRule.onAllNodes(hasTestTag(HomeTags.REFRESH_ERROR)).assertCountEquals(0)
    }

    @Test
    fun losingTheNetworkShowsOfflineThenBackOnlineThenHides() {
        launch()
        waitForHome()

        connectivity.setOnline(false)
        waitForBanner(R.string.connectivity_offline)
        composeRule.onNodeWithTag(FakeOpenSubsonicServer.TRACK_TILE_TAG).assertIsDisplayed()

        connectivity.setOnline(true)
        waitForBanner(R.string.connectivity_back_online)
        waitForNoBanner()
        composeRule.onNodeWithTag(FakeOpenSubsonicServer.TRACK_TILE_TAG).assertIsDisplayed()
    }

    @Test
    fun aServerThatStopsAnsweringShowsUnreachableThenReachableAgainThenHides() {
        launch()
        waitForHome()

        fake.down = true
        pullUntil(banner(R.string.connectivity_server_unreachable))
        // The error line stays hidden while the banner shows, and the cached home stays.
        composeRule.onAllNodes(hasTestTag(HomeTags.REFRESH_ERROR)).assertCountEquals(0)
        composeRule.onNodeWithTag(FakeOpenSubsonicServer.TRACK_TILE_TAG).assertIsDisplayed()

        fake.down = false
        pullUntil(banner(R.string.connectivity_server_back_online))
        waitForNoBanner()
    }

    @Test
    fun anEmptyCacheWithTheServerDownShowsTheServerUnreachableState() {
        fake.down = true
        launch()

        waitForEmptyState(HomeR.string.home_server_unreachable_body)
        waitForBanner(R.string.connectivity_server_unreachable)
        composeRule.onNode(emptyState(HomeR.string.home_server_unreachable_title)).assertIsDisplayed()

        fake.down = false
        composeRule.onNodeWithText(text(HomeR.string.home_retry)).performClick()
        waitForHome()
        waitForBanner(R.string.connectivity_server_back_online)
        waitForNoBanner()
    }

    @Test
    fun anEmptyCacheWithoutNetworkShowsTheNoConnectionState() {
        connectivity.setOnline(false)
        launch()

        waitForEmptyState(HomeR.string.home_offline_body)
        waitForBanner(R.string.connectivity_offline)
        composeRule.onNode(emptyState(HomeR.string.home_offline_title)).assertIsDisplayed()
        composeRule.onAllNodes(emptyState(HomeR.string.home_server_unreachable_body)).assertCountEquals(0)

        connectivity.setOnline(true)
        waitForBanner(R.string.connectivity_back_online)
        waitForNoBanner()
        waitForHome()
    }

    @Test
    fun rejectedCredentialsOnTheHomeBringBackTheAddServerFormWithTheCredentialsError() {
        fake.homeError = CODE_WRONG_CREDENTIALS
        launch()

        composeRule.waitUntilExactlyOneExists(
            hasText(text(ServerR.string.add_server_error_credentials)) and inTag(AddServerTags.FIELD_ERROR),
            TIMEOUT_MILLIS
        )
        composeRule.onNodeWithTag(FakeOpenSubsonicServer.TRACK_TILE_TAG).assertDoesNotExist()
    }

    private fun assertNoBanner() {
        BANNERS.forEach { composeRule.onAllNodes(banner(it)).assertCountEquals(0) }
    }

    private companion object {
        const val CODE_WRONG_CREDENTIALS = 40
        const val TIMEOUT_MILLIS = 15_000L
        val BANNERS = listOf(
            R.string.connectivity_offline,
            R.string.connectivity_server_unreachable,
            R.string.connectivity_back_online,
            R.string.connectivity_server_back_online
        )
    }
}
