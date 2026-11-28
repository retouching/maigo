package party.maigo.music.core.database

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.model.DomainError

@RunWith(RobolectricTestRunner::class)
class StorageErrorsTest {
    @Test
    fun `a lost key maps to StorageKeyLost, even wrapped`() {
        assertEquals(DomainError.StorageKeyLost, DatabaseKeyLostException("gone").toStorageError())
        assertEquals(
            DomainError.StorageKeyLost,
            IllegalStateException("wrapped", DatabaseKeyLostException("gone")).toStorageError()
        )
    }

    @Test
    fun `damaged or mismatched files map to StorageCorrupted`() {
        assertEquals(DomainError.StorageCorrupted, SQLiteDatabaseCorruptException("corrupt").toStorageError())
        assertEquals(DomainError.StorageCorrupted, SQLiteNotADatabaseException("notadb").toStorageError())
        assertEquals(
            DomainError.StorageCorrupted,
            SQLiteException("file is not a database (code 26 SQLITE_NOTADB)").toStorageError()
        )
    }

    @Test
    fun `a full disk maps to StorageFull`() {
        assertEquals(DomainError.StorageFull, SQLiteFullException("full").toStorageError())
        assertEquals(DomainError.StorageFull, ErrnoException("write", OsConstants.ENOSPC).toStorageError())
        assertEquals(
            DomainError.StorageFull,
            RuntimeException(IOException("write failed: ENOSPC (No space left on device)")).toStorageError()
        )
    }

    @Test
    fun `anything else maps to StorageError`() {
        assertEquals(DomainError.StorageError, SQLiteException("disk I/O error").toStorageError())
        assertEquals(DomainError.StorageError, IOException("permission denied").toStorageError())
        assertEquals(DomainError.StorageError, IllegalStateException("closed").toStorageError())
    }
}
