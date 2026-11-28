package party.maigo.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import party.maigo.music.feature.server.AddServerTags
import party.maigo.music.feature.server.R as ServerR

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val composeRule = createAndroidComposeRule<MainActivity>()

    /** Deletes the database and the secrets before the activity starts, like a fresh install. */
    private val freshInstall = object : ExternalResource() {
        override fun before() {
            listOf("", "-wal", "-shm", "-journal").forEach { context.getDatabasePath("maigo.db$it").delete() }
            File(context.filesDir, "secrets.bin").delete()
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(freshInstall).around(composeRule)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aFreshInstallOpensTheAddServerScreen() {
        composeRule.waitUntilExactlyOneExists(hasTestTag(AddServerTags.CONNECT), timeoutMillis = 10_000)

        composeRule.onNodeWithText(context.getString(ServerR.string.add_server_title)).assertIsDisplayed()
        composeRule.onNodeWithTag(AddServerTags.ADDRESS).assertIsDisplayed()
    }
}
