package party.maigo.music.core.testing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RecordingLoggerTest {
    @Test
    fun `entries keep call order and levels`() {
        val logger = RecordingLogger()
        val boom = IllegalStateException("boom")

        logger.debug("T", "a")
        logger.info("T", "b")
        logger.warn("T", "c", boom)
        logger.error("T", "d")

        assertEquals(
            listOf(
                RecordingLogger.Entry(RecordingLogger.Level.DEBUG, "T", "a", null),
                RecordingLogger.Entry(RecordingLogger.Level.INFO, "T", "b", null),
                RecordingLogger.Entry(RecordingLogger.Level.WARN, "T", "c", boom),
                RecordingLogger.Entry(RecordingLogger.Level.ERROR, "T", "d", null)
            ),
            logger.entries
        )
    }
}
