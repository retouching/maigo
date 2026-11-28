package party.maigo.music.core.common

/**
 * Production [Clock]. The only place allowed to read the system time.
 */
class SystemClock : Clock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
}
