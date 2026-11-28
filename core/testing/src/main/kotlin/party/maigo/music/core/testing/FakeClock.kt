package party.maigo.music.core.testing

import party.maigo.music.core.common.Clock

/** Manually advanced [Clock] for deterministic timestamps. */
class FakeClock(private var nowMillis: Long = 0L) : Clock {
    override fun nowEpochMillis(): Long = nowMillis

    fun advanceBy(millis: Long) {
        nowMillis += millis
    }

    fun set(millis: Long) {
        nowMillis = millis
    }
}
