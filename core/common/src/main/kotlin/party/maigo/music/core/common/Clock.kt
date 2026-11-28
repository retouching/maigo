package party.maigo.music.core.common

import java.time.ZoneId

/**
 * Injectable time source to keep timestamps deterministic in unit tests.
 */
interface Clock {
    fun nowEpochMillis(): Long

    /** The time zone used to read the local time of day, so a test can pin it. */
    fun zone(): ZoneId
}
