package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.rememberStartAnchoredLazyListState

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoStartAnchoredLazyListStateTest {
    @get:Rule
    val rule = createComposeRule()

    private var keys by mutableStateOf(listOf("b", "c", "d", "e", "f", "g", "h", "i"))

    private fun setRow(): Unit = rule.setContent {
        val current = keys
        val state = rememberStartAnchoredLazyListState(current.firstOrNull())
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.width(250.dp).testTag("row")
        ) {
            items(current, key = { it }) { Box(Modifier.width(100.dp).fillMaxHeight().testTag(it)) }
        }
    }

    @Test
    fun rowAtItsStartShowsTheItemInsertedAtTheFront() {
        setRow()
        rule.runOnIdle { keys = listOf("a") + keys }
        rule.waitForIdle()
        rule.onNodeWithTag("a").assertIsDisplayed()
        rule.onNodeWithTag("b").assertIsDisplayed()
    }

    @Test
    fun scrolledRowKeepsItsItemWhenAnItemIsInsertedAtTheFront() {
        setRow()
        rule.onNodeWithTag("row").performScrollToIndex(3)
        rule.waitForIdle()
        rule.runOnIdle { keys = listOf("a") + keys }
        rule.waitForIdle()
        rule.onNodeWithTag("e").assertIsDisplayed()
        assertEquals(false, rule.onAllNodesWithTagExists("a"))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagExists(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
}
