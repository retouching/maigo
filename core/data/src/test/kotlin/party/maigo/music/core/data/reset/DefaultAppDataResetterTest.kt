package party.maigo.music.core.data.reset

import android.content.Context
import androidx.room.Room
import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.testing.FakeSecretStore
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultAppDataResetterTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "reset-test.db"
    private val file: File get() = context.getDatabasePath(name)
    private val secrets = FakeSecretStore()
    private val logger = RecordingLogger()
    private val origins = KnownServerOrigins()
    private val holder = MaigoDatabaseHolder(file) {
        Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
    }
    private val entity = ServerEntity("s1", "OPEN_SUBSONIC", "Home", "navidrome", "0.58.0", "1.16.1", true, 1L)

    @Before
    fun setUp() {
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        holder.close()
        context.deleteDatabase(name)
    }

    private fun resetter(store: SecretStore = secrets) =
        DefaultAppDataResetter(holder, store, TestDispatcherProvider(UnconfinedTestDispatcher()), logger, origins)

    @Test
    fun `reset deletes the database and every secret, then a fresh database opens`() = runTest {
        holder.database.serverDao().insert(entity)
        secrets.write("db/passphrase", byteArrayOf(1))
        secrets.write("server/s1/credentials", byteArrayOf(2))

        assertEquals(AppResult.Success(Unit), resetter().reset())

        assertFalse(file.exists())
        assertTrue(secrets.keys.isEmpty())
        assertNull(holder.database.serverDao().observeFirst().first())
    }

    @Test
    fun `reset forgets the saved server origins`() = runTest {
        origins.setSaved(listOf("https://music.example"))
        assertTrue(origins.contains("https://music.example".toHttpUrl()))

        resetter().reset()

        assertFalse(origins.contains("https://music.example".toHttpUrl()))
    }

    @Test
    fun `a failing secret store maps to StorageError and logs no throwable`() = runTest {
        val failing = object : SecretStore by secrets {
            override suspend fun clear() = throw IOException("keystore gone at /data/secret-path")
        }

        assertEquals(AppResult.Failure(DomainError.StorageError), resetter(failing).reset())

        assertTrue(logger.entries.isNotEmpty())
        assertTrue(logger.entries.all { it.throwable == null && !it.message.contains("secret-path") })
    }

    @Test
    fun `a database recreated while the secrets are cleared is deleted too`() = runTest {
        holder.database.serverDao().insert(entity)
        val recreating = object : SecretStore by secrets {
            override suspend fun clear() {
                HolderServerDao(holder).insert(entity)
                secrets.clear()
            }
        }

        assertEquals(AppResult.Success(Unit), resetter(recreating).reset())

        assertFalse(file.exists())
    }

    @Test
    fun `database files that cannot be deleted map to StorageError and keep the secrets`() = runTest {
        secrets.write("db/passphrase", byteArrayOf(1))
        val journal = File(file.path + "-journal").apply { mkdirs() }
        File(journal, "child").writeBytes(byteArrayOf(1))
        try {
            assertEquals(AppResult.Failure(DomainError.StorageError), resetter().reset())
        } finally {
            journal.deleteRecursively()
        }

        assertTrue(logger.entries.isNotEmpty())
        assertEquals(setOf("db/passphrase"), secrets.keys)
    }
}
