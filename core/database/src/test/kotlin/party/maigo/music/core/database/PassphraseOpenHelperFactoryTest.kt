package party.maigo.music.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.testing.FakeSecretStore
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@RunWith(RobolectricTestRunner::class)
class PassphraseOpenHelperFactoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "factory-test.db"
    private val file: File get() = context.getDatabasePath(name)
    private val store = CountingSecretStore(FakeSecretStore())

    @Before
    fun setUp() {
        file.parentFile?.mkdirs()
        // An existing file without a stored key is a lost key.
        file.writeBytes(byteArrayOf(1, 2, 3))
    }

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    private fun helper(): SupportSQLiteOpenHelper {
        val dispatchers = TestDispatcherProvider(Dispatchers.Unconfined)
        val factory = PassphraseOpenHelperFactory(DatabasePassphrase(store, file, RecordingLogger()), dispatchers)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }
            )
            .build()
        return factory.create(configuration)
    }

    private fun assertKeyLost(helper: SupportSQLiteOpenHelper) {
        try {
            helper.writableDatabase
            fail("Expected a lost key failure")
        } catch (_: DatabaseKeyLostException) {
            // expected
        }
    }

    @Test
    fun `a failed open is not cached and the next open reads the passphrase again`() {
        val helper = helper()

        assertKeyLost(helper)
        assertKeyLost(helper)

        assertEquals(2, store.reads)
    }

    @Test
    fun `closing after a failed open allows another attempt`() {
        val helper = helper()
        assertKeyLost(helper)

        helper.close()
        assertKeyLost(helper)

        assertEquals(2, store.reads)
    }

    private class CountingSecretStore(private val delegate: SecretStore) : SecretStore by delegate {
        @Volatile
        var reads = 0

        override suspend fun read(key: String): ByteArray? {
            reads++
            return delegate.read(key)
        }
    }
}
