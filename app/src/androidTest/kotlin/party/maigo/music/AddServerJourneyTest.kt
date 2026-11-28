package party.maigo.music

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.feature.server.AddServerTags

/**
 * End-to-end add-server journey on the real Hilt graph, with an in-memory database, in-memory secrets and a
 * local `MockWebServer` standing in for the Navidrome server. The "relaunch" reopens the Activity in the same
 * process and Hilt component, so it checks routing from the saved server, not persistence on disk (that is
 * covered by `EncryptedDatabaseTest`). Elements are found by test tag, so the
 * test does not depend on the device language.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class AddServerJourneyTest {
    private val hiltRule = HiltAndroidRule(this)
    private val composeRule = createEmptyComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(hiltRule)
        .around(InjectAndCloseDatabaseRule(hiltRule) { holder })
        .around(composeRule)

    @Inject
    lateinit var holder: MaigoDatabaseHolder

    private val server = MockWebServer()
    private val pings = AtomicInteger()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        server.close()
    }

    /**
     * Answers the validation ping with [pingBody] and every other Subsonic call (the home refreshes after the
     * save) with [otherBody], an empty successful response by default.
     */
    private fun serve(pingBody: String, otherBody: String = OK_EMPTY) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val isPing = request.url.encodedPath == "/rest/ping.view"
                if (isPing) pings.incrementAndGet()
                return MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(if (isPing) pingBody else otherBody)
                    .build()
            }
        }
    }

    private fun greeting() = composeRule.onNode(isHeading() and hasText("alice", substring = true))

    private fun launch() {
        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun field(tag: String): SemanticsNodeInteraction = composeRule.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag))
    )

    private fun waitForTag(tag: String) {
        composeRule.waitUntilExactlyOneExists(hasTestTag(tag), timeoutMillis = TIMEOUT_MILLIS)
    }

    private fun waitForGreeting() {
        composeRule.waitUntilExactlyOneExists(isHeading() and hasText("alice", substring = true), TIMEOUT_MILLIS)
    }

    private fun fillCredentials(password: String) {
        waitForTag(AddServerTags.CONNECT)
        field(AddServerTags.ADDRESS).performTextInput("http://localhost:${server.port}")
        field(AddServerTags.USERNAME).performTextInput("alice")
        field(AddServerTags.PASSWORD).performTextInput(password)
    }

    private fun clickWhenEnabled(tag: String) {
        composeRule.waitUntilAtLeastOneExists(hasTestTag(tag) and isEnabled(), TIMEOUT_MILLIS)
        waitForStableBounds(tag)
        composeRule.onNodeWithTag(tag).performClick()
    }

    /** The keyboard inset animation is not tracked by Compose idling: click only once the node stopped moving. */
    private fun waitForStableBounds(tag: String) {
        var last: Rect? = null
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.waitForIdle()
            val now = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val stable = now == last
            last = now
            Thread.sleep(BOUNDS_POLL_MILLIS)
            stable
        }
    }

    private fun confirmCleartextDialog() {
        clickWhenEnabled(AddServerTags.CONNECT)
        waitForTag(AddServerTags.CLEARTEXT_DIALOG)
        composeRule.onNodeWithTag(AddServerTags.CLEARTEXT_CONFIRM).performClick()
    }

    @Test
    fun aFreshInstallAddsAServerThenRoutesStraightToTheHomeOnRelaunch() {
        server.start()
        serve(OK_PING)
        launch()

        fillCredentials(password = "secret")
        confirmCleartextDialog()

        waitForTag(AddServerTags.CONNECTED)
        composeRule.onNodeWithTag(AddServerTags.CONNECTED).assertTextContains("Navidrome", substring = true)
        field(AddServerTags.NAME).assertTextContains("Navidrome")

        val ping = checkNotNull(server.takeRequest(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            "the validation request never reached the server"
        }
        assertEquals("/rest/ping.view", ping.url.encodedPath)
        val userAgent = ping.headers["User-Agent"].orEmpty()
        assertTrue("unexpected User-Agent: $userAgent", FULL_USER_AGENT.matches(userAgent))
        assertTrue(userAgent.startsWith("maigo/${BuildConfig.VERSION_NAME}+"))

        clickWhenEnabled(AddServerTags.SAVE)
        waitForGreeting()
        greeting().assertIsDisplayed()

        launch()
        waitForGreeting()
        greeting().assertIsDisplayed()
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertDoesNotExist()
        // The relaunch goes straight to the home: the only validation ping is the one of the add-server form.
        assertEquals(1, pings.get())
    }

    @Test
    fun aWrongPasswordShowsTheCredentialsErrorAndStaysOnTheForm() {
        server.start()
        serve(WRONG_CREDENTIALS)
        launch()

        fillCredentials(password = "wrong")
        confirmCleartextDialog()

        waitForTag(AddServerTags.FIELD_ERROR)
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertIsDisplayed()
        composeRule.onNodeWithTag(AddServerTags.NAME).assertDoesNotExist()
    }

    @Test
    fun rejectedCredentialsOnTheHomeRefreshForgetTheServerAndReopenTheFormPrefilled() {
        server.start()
        serve(OK_PING, otherBody = WRONG_CREDENTIALS)
        launch()

        fillCredentials(password = "secret")
        confirmCleartextDialog()
        waitForTag(AddServerTags.CONNECTED)
        clickWhenEnabled(AddServerTags.SAVE)

        // The home opens, its refresh is refused (Subsonic error 40): the form comes back with the credentials alert.
        waitForTag(AddServerTags.FIELD_ERROR)
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertIsDisplayed()
        field(AddServerTags.ADDRESS).assertTextContains("http://localhost:${server.port}")
        field(AddServerTags.USERNAME).assertTextContains("alice")
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertIsNotEnabled()
        composeRule.onNode(isHeading() and hasText("alice", substring = true)).assertDoesNotExist()

        // The server is forgotten: a relaunch asks for a server again instead of opening the home.
        launch()
        waitForTag(AddServerTags.CONNECT)
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertDoesNotExist()
    }

    @Test
    fun aForbiddenOperationOnTheHomeRefreshKeepsTheServerAndShowsLoadingFailed() {
        server.start()
        serve(OK_PING, otherBody = NOT_AUTHORIZED)
        launch()

        fillCredentials(password = "secret")
        confirmCleartextDialog()
        waitForTag(AddServerTags.CONNECTED)
        clickWhenEnabled(AddServerTags.SAVE)

        composeRule.waitUntilExactlyOneExists(hasText("Loading failed"), TIMEOUT_MILLIS)
        composeRule.onNodeWithTag(AddServerTags.CONNECT).assertDoesNotExist()
        composeRule.onNodeWithTag(AddServerTags.FIELD_ERROR).assertDoesNotExist()
    }

    private companion object {
        val FULL_USER_AGENT =
            Regex("""^maigo/\d+\.\d+\.\d+\+\d+ \(Android [^;)]+; API \d+; debug\) okhttp/\d+\.\d+\.\d+$""")
        const val TIMEOUT_MILLIS = 10_000L
        const val BOUNDS_POLL_MILLIS = 100L
        const val REQUEST_TIMEOUT_SECONDS = 5L
        const val OK_PING = """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome",""" +
            """"serverVersion":"0.54.0","openSubsonic":true}}"""
        const val OK_EMPTY = """{"subsonic-response":{"status":"ok","version":"1.16.1"}}"""
        const val NOT_AUTHORIZED = """{"subsonic-response":{"status":"failed","version":"1.16.1",""" +
            """"error":{"code":50,"message":"Not authorized"}}}"""
        const val WRONG_CREDENTIALS = """{"subsonic-response":{"status":"failed","version":"1.16.1",""" +
            """"error":{"code":40,"message":"Wrong username or password"}}}"""
    }
}
