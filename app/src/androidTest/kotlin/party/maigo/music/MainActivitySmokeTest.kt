package party.maigo.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.feature.server.AddServerTags

/** The Hilt test modules give every test an empty in-memory database and secret store: a fresh install. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    private val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var holder: MaigoDatabaseHolder

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(hiltRule)
        .around(InjectAndCloseDatabaseRule(hiltRule) { holder })
        .around(composeRule)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aFreshInstallOpensTheAddServerScreen() {
        composeRule.waitUntilExactlyOneExists(hasTestTag(AddServerTags.CONNECT), timeoutMillis = 10_000)

        composeRule.onNodeWithTag(AddServerTags.TITLE).assertIsDisplayed()
        composeRule.onNodeWithTag(AddServerTags.ADDRESS).assertIsDisplayed()
    }
}
