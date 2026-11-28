package party.maigo.music.core.testing

import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FakeClockTest {
    @Test
    fun `advance moves time forward`() {
        val clock = FakeClock(1_000)

        clock.advanceBy(500)

        assertEquals(1_500, clock.nowEpochMillis())
    }

    @Test
    fun `zone is UTC by default and can be changed`() {
        val clock = FakeClock()

        assertEquals(ZoneOffset.UTC, clock.zone())

        clock.zoneId = ZoneId.of("Asia/Tokyo")

        assertEquals(ZoneId.of("Asia/Tokyo"), clock.zone())
    }
}
