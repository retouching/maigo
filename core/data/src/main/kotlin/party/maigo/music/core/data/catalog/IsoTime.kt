package party.maigo.music.core.data.catalog

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** The dates of the OpenSubsonic answers. */
internal object IsoTime {
    /** ISO 8601 (any fraction length, up to nanoseconds) to epoch millis; null when absent, unparsable or pre-1970. */
    fun epochMillis(iso: String?): Long? {
        val instant = iso?.takeIf(String::isNotBlank)?.let { parseInstant(it) }
        val millis = try {
            instant?.toEpochMilli()
        } catch (_: ArithmeticException) {
            null
        }
        return millis?.takeIf { it > 0 }
    }

    private fun parseInstant(iso: String): Instant? = try {
        Instant.parse(iso)
    } catch (_: DateTimeParseException) {
        try {
            OffsetDateTime.parse(iso).toInstant()
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
