package party.maigo.music.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor

class CoverPlaceholdersTest {
    @Test
    fun `a key always gives the same colors`() {
        assertEquals(coverPlaceholderFor("al-1"), coverPlaceholderFor("al-1"))
    }

    @Test
    fun `different keys give different hues`() {
        val distinct = (1..24).map { coverPlaceholderFor("al-$it").start }.toSet()

        assertTrue("only ${distinct.size} distinct starts", distinct.size >= 12)
    }

    @Test
    fun `the two colors differ and are opaque`() {
        val placeholder = coverPlaceholderFor("al-1")

        assertNotEquals(placeholder.start, placeholder.end)
        assertEquals(1f, placeholder.start.alpha)
        assertEquals(1f, placeholder.end.alpha)
    }

    @Test
    fun `an empty key still gives colors`() {
        assertNotEquals(Color.Unspecified, coverPlaceholderFor("").start)
    }
}
