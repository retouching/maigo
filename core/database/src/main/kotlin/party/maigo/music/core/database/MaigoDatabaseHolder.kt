package party.maigo.music.core.database

import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest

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

    /** Incremented by every [close] and [closeAndDeleteFiles], the latter once the files are gone. */
    val generation: StateFlow<Long> = generations.asStateFlow()

    /** The open instance, built on first access. Building does no I/O: Room opens the file on the first query. */
    val database: MaigoDatabase
        @Synchronized get() = current ?: build().also { current = it }

    /**
     * True when [database] is no longer the current instance: a reset closed it (closing clears [current] before
     * closing). An instance that never opened (lost or wrong key, damaged file) is still current, so it is not.
     */
    @Synchronized
    fun isSuperseded(database: MaigoDatabase): Boolean = current !== database

    /** Closes the current instance, if any. The next [database] access builds a new one. */
    @Synchronized
    fun close() {
        closeCurrent()
        generations.value += 1
    }

    /**
     * Closes the database, then deletes its file and the `-wal`, `-shm` and `-journal` companions.
     * Returns false when a file could not be deleted. The generation changes only once the files are gone: a
     * collector resumed by it (possibly right here, on this thread) must not build the next instance, then see
     * its file deleted under it.
     */
    @Synchronized
    fun closeAndDeleteFiles(): Boolean {
        closeCurrent()
        val deleted = FILE_SUFFIXES
            .map { File(databaseFile.path + it) }
            .map { !it.exists() || it.delete() }
            .all { it }
        generations.value += 1
        return deleted
    }

    private fun closeCurrent() {
        val closing = current
        current = null
        closing?.close()
    }

    private companion object {
        val FILE_SUFFIXES = listOf("", "-wal", "-shm", "-journal")
    }
}

/**
 * Rethrows the failures of this flow unless [database] was superseded by a reset: closing it fails the query Room
 * re-runs in the background before the generation changes, and that error belongs to a dead instance. The flow then
 * ends and the next generation takes over.
 */
internal fun <T> Flow<T>.catchSuperseded(holder: MaigoDatabaseHolder, database: MaigoDatabase): Flow<T> =
    catch { error -> if (!holder.isSuperseded(database)) throw error }

/** Runs [query] on the current database, again on each new one after a reset, ignoring errors of dead instances. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> MaigoDatabaseHolder.observe(query: (MaigoDatabase) -> Flow<T>): Flow<T> = generation.flatMapLatest {
    val database = database
    query(database).catchSuperseded(this, database)
}
