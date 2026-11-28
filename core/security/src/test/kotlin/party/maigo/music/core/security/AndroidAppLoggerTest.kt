package party.maigo.music.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import party.maigo.music.core.common.SecretRedactor

@RunWith(RobolectricTestRunner::class)
class AndroidAppLoggerTest {
    // android.util.Log priorities, as ShadowLog reports them.
    private companion object {
        const val DEBUG = 3
        const val INFO = 4
        const val WARN = 5
        const val ERROR = 6
    }

    private fun emitAll(logger: AndroidAppLogger) {
        ShadowLog.clear()
        logger.debug("T", "debug ?t=tok")
        logger.info("T", "info")
        logger.warn("T", "warn")
        logger.error("T", "error")
    }

    private fun priorities() = ShadowLog.getLogs().map { it.type }

    @Test
    fun `debug builds write every level, redacted`() {
        emitAll(AndroidAppLogger(SecretRedactor(), verbose = true))
        assertEquals(listOf(DEBUG, INFO, WARN, ERROR), priorities())
        assertEquals("debug ?t=[REDACTED]", ShadowLog.getLogs().first().msg)
    }

    @Test
    fun `release builds drop debug and info`() {
        emitAll(AndroidAppLogger(SecretRedactor(), verbose = false))
        assertEquals(listOf(WARN, ERROR), priorities())
    }

    @Test
    fun `release builds still redact warnings and errors, throwable messages included`() {
        val logger = AndroidAppLogger(SecretRedactor(), verbose = false)
        ShadowLog.clear()
        logger.warn("T", "warn ?t=tok&s=salt")
        logger.error("T", "error ?p=hunter2", IllegalStateException("failed at ?u=alice&t=tok2"))
        val text = ShadowLog.getLogs().joinToString("\n") { it.msg }
        assertEquals(listOf(WARN, ERROR), priorities())
        for (secret in listOf("tok", "salt", "hunter2", "alice", "tok2")) {
            assertFalse("leaks $secret", text.contains(secret))
        }
        assertTrue(text.contains("[REDACTED]"))
    }
}
