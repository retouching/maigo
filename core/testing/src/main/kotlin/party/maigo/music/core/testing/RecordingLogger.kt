package party.maigo.music.core.testing

import java.util.concurrent.CopyOnWriteArrayList
import party.maigo.music.core.common.AppLogger

/** [AppLogger] that records every call in order for assertions. */
class RecordingLogger : AppLogger {
    enum class Level { DEBUG, INFO, WARN, ERROR }

    data class Entry(val level: Level, val tag: String, val message: String, val throwable: Throwable?)

    private val recorded = CopyOnWriteArrayList<Entry>()

    val entries: List<Entry> get() = recorded.toList()

    override fun debug(tag: String, message: String) {
        recorded += Entry(Level.DEBUG, tag, message, null)
    }

    override fun info(tag: String, message: String) {
        recorded += Entry(Level.INFO, tag, message, null)
    }

    override fun warn(tag: String, message: String, throwable: Throwable?) {
        recorded += Entry(Level.WARN, tag, message, throwable)
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        recorded += Entry(Level.ERROR, tag, message, throwable)
    }
}
