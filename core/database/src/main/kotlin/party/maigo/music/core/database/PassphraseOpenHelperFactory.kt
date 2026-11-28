package party.maigo.music.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.future
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import party.maigo.music.core.common.DispatcherProvider

/**
 * SQLCipher open-helper factory that resolves the passphrase on the first open instead of at
 * construction, because reading it from the `SecretStore` is a suspend call and production code
 * may not use `runBlocking`.
 *
 * Room opens the database from its own query executor thread, never the main thread. The helper
 * hands the read to the IO dispatcher and waits on a `CompletableFuture`, so only that background
 * thread blocks, once per successful open.
 *
 * Nothing is cached after a failed open: a missing key, a wrong key or a damaged file leaves the helper
 * unopened, so the next query resolves the passphrase and opens the file again (a retry, or a fresh
 * database after a reset).
 *
 * The passphrase array is not zeroed right after the first open: SQLCipher keeps the reference in
 * its configuration and keys every later pooled connection from it. It is zeroed when the helper
 * is closed instead.
 */
class PassphraseOpenHelperFactory(
    private val passphrase: DatabasePassphrase,
    private val dispatchers: DispatcherProvider
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        LazyHelper(configuration)

    private inner class LazyHelper(private val configuration: SupportSQLiteOpenHelper.Configuration) :
        SupportSQLiteOpenHelper {
        private var delegate: SupportSQLiteOpenHelper? = null
        private var key: ByteArray? = null
        private var walEnabled = false

        override val databaseName: String? get() = configuration.name

        @Synchronized
        override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
            walEnabled = enabled
            delegate?.setWriteAheadLoggingEnabled(enabled)
        }

        override val writableDatabase: SupportSQLiteDatabase get() = open().writableDatabase

        override val readableDatabase: SupportSQLiteDatabase get() = open().readableDatabase

        @Synchronized
        override fun close() {
            delegate?.close()
            delegate = null
            key?.fill(0)
            key = null
        }

        @Synchronized
        private fun open(): SupportSQLiteOpenHelper {
            delegate?.let { return it }
            val bytes = resolvePassphrase()
            key = bytes
            var created: SupportSQLiteOpenHelper? = null
            var opened = false
            try {
                System.loadLibrary("sqlcipher")
                val helper = SupportOpenHelperFactory(bytes, null, walEnabled).create(configuration)
                created = helper
                helper.setWriteAheadLoggingEnabled(walEnabled)
                // Opens the file now, so a wrong key or a damaged file fails here and is never cached.
                check(helper.writableDatabase.isOpen) { "SQLCipher did not open the database" }
                delegate = helper
                opened = true
                return helper
            } finally {
                if (!opened) {
                    created?.close()
                    bytes.fill(0)
                    key = null
                }
            }
        }

        private fun resolvePassphrase(): ByteArray {
            val future = CoroutineScope(dispatchers.io).future { passphrase.obtain() }
            return try {
                future.get()
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            } catch (e: InterruptedException) {
                future.cancel(true)
                Thread.currentThread().interrupt()
                throw e
            }
        }
    }
}
