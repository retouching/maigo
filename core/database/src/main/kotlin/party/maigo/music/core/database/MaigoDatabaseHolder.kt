package party.maigo.music.core.database

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the single [MaigoDatabase] of the process and lets it be closed and rebuilt in place.
 *
 * Room cannot be reopened with another passphrase or after its file is deleted, so a reset closes the
 * instance through [closeAndDeleteFiles] and the next [database] access builds a fresh one from [build].
 * DAO consumers go through delegating DAOs (`HolderServerDao`): calls resolve [database] each time, and
 * flows restart on every [generation] change, so collectors running during a reset follow the new database.
 *
 * Room's `close()` waits for queries in flight; a call that already holds the old instance fails afterwards.
 */
class MaigoDatabaseHolder(private val databaseFile: File, private val build: () -> MaigoDatabase) {
    private var current: MaigoDatabase? = null
    private val generations = MutableStateFlow(0L)

    /** Incremented by every [close]. Delegating DAOs switch their flows to the new instance when it changes. */
    val generation: StateFlow<Long> = generations.asStateFlow()

    /** The open instance, built on first access. Building does no I/O: Room opens the file on the first query. */
    val database: MaigoDatabase
        @Synchronized get() = current ?: build().also { current = it }

    /** Closes the current instance, if any. The next [database] access builds a new one. */
    @Synchronized
    fun close() {
        val closing = current
        current = null
        closing?.close()
        generations.value += 1
    }

    /**
     * Closes the database, then deletes its file and the `-wal`, `-shm` and `-journal` companions.
     * Returns false when a file could not be deleted.
     */
    @Synchronized
    fun closeAndDeleteFiles(): Boolean {
        close()
        return FILE_SUFFIXES
            .map { File(databaseFile.path + it) }
            .map { !it.exists() || it.delete() }
            .all { it }
    }

    private companion object {
        val FILE_SUFFIXES = listOf("", "-wal", "-shm", "-journal")
    }
}
