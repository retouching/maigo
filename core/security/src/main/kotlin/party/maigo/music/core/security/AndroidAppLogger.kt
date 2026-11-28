@file:Suppress("ForbiddenImport") // the only production caller of android.util.Log

package party.maigo.music.core.security

import android.util.Log
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretRedactor

/**
 * [AppLogger] writing to Logcat. The only production caller of [android.util.Log]; every message and
 * throwable message goes through [SecretRedactor] first. With [verbose] off (release builds), debug and
 * info are dropped, so Logcat only gets warnings and errors.
 */
class AndroidAppLogger(private val redactor: SecretRedactor, private val verbose: Boolean = true) : AppLogger {
    override fun debug(tag: String, message: String) {
        if (verbose) Log.d(tag, redactor.redact(message))
    }

    override fun info(tag: String, message: String) {
        if (verbose) Log.i(tag, redactor.redact(message))
    }

    override fun warn(tag: String, message: String, throwable: Throwable?) {
        Log.w(tag, compose(message, throwable))
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        Log.e(tag, compose(message, throwable))
    }

    private fun compose(message: String, throwable: Throwable?): String {
        val lines = mutableListOf(redactor.redact(message))
        var current = throwable
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            lines += "${if (depth == 0) "" else "Caused by: "}${current.javaClass.name}: " +
                redactor.redact(current.message.orEmpty())
            current = current.cause?.takeUnless { it === current }
            depth++
        }
        return lines.joinToString("\n")
    }

    private companion object {
        const val MAX_CAUSE_DEPTH = 5
    }
}
