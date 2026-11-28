package party.maigo.music.core.testing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FakeClockTest {
    @Test
    fun `advance moves time forward`() {
        val clock = FakeClock(1_000)

        clock.advanceBy(500)

        assertEquals(1_500, clock.nowEpochMillis())
    }
}
