package party.maigo.music.core.common

import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SystemClockTest {
    @Test
    fun `zone is the system default zone`() {
        assertEquals(ZoneId.systemDefault(), SystemClock().zone())
    }
}
