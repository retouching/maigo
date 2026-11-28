package party.maigo.music.core.testing

import java.time.ZoneId
import java.time.ZoneOffset
import party.maigo.music.core.common.Clock

/** Manually advanced [Clock] for deterministic timestamps. The zone is UTC until [zoneId] is set. */
class FakeClock(private var nowMillis: Long = 0L, var zoneId: ZoneId = ZoneOffset.UTC) : Clock {
    override fun nowEpochMillis(): Long = nowMillis

    override fun zone(): ZoneId = zoneId

    fun advanceBy(millis: Long) {
        nowMillis += millis
    }

    fun set(millis: Long) {
        nowMillis = millis
    }
}
