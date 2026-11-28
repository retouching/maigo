package party.maigo.music.core.common

import java.time.ZoneId

/**
 * Production [Clock]. The only place allowed to read the system time and time zone.
 */
class SystemClock : Clock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()

    override fun zone(): ZoneId = ZoneId.systemDefault()
}
