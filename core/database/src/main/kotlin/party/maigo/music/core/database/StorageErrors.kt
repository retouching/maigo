package party.maigo.music.core.database

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException
import party.maigo.music.core.model.DomainError

private const val NOT_A_DATABASE = "file is not a database"
private const val NO_SPACE = "ENOSPC"

/**
 * Classifies a failure to open or use the local database, looking through the whole cause chain:
 * lost key, damaged or mismatched file (SQLCipher reports a wrong key as "file is not a database"),
 * full disk, or [DomainError.StorageError] for anything else.
 */
fun Throwable.toStorageError(): DomainError {
    val chain = generateSequence(this) { it.cause }.take(MAX_DEPTH).toList()
    return when {
        chain.any { it is DatabaseKeyLostException } -> DomainError.StorageKeyLost
        chain.any { it.isFull() } -> DomainError.StorageFull
        chain.any { it.isCorrupted() } -> DomainError.StorageCorrupted
        else -> DomainError.StorageError
    }
}

private fun Throwable.isCorrupted(): Boolean = this is SQLiteDatabaseCorruptException ||
    this is SQLiteNotADatabaseException ||
    message.orEmpty().contains(NOT_A_DATABASE, ignoreCase = true)

private fun Throwable.isFull(): Boolean = this is SQLiteFullException ||
    (this is ErrnoException && errno == OsConstants.ENOSPC) ||
    (this is IOException && message.orEmpty().contains(NO_SPACE))

private const val MAX_DEPTH = 16
