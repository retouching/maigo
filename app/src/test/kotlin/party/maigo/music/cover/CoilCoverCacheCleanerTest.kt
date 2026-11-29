package party.maigo.music.cover

import android.content.Context
import coil3.ImageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.data.cover.CoverArtUrls
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.network.opensubsonic.OpenSubsonicProvider
import party.maigo.music.core.network.opensubsonic.SubsonicAuth
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.fakes.FakeServerRepository

@RunWith(RobolectricTestRunner::class)
class CoilCoverCacheCleanerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var cacheDir: File
    private lateinit var loader: ImageLoader

    @Before
    fun setUp() {
        cacheDir = File(context.cacheDir, "covers").apply { deleteRecursively() }
        val urls = CoverArtUrls(
            FakeServerRepository(),
            OpenSubsonicProvider(
                client = OkHttpClient(),
                json = NetworkModule.provideJson(),
                auth = SubsonicAuth(),
                dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
                origins = KnownServerOrigins()
            )
        )
        loader = CoilModule.provideImageLoader(context, OkHttpClient(), CoverFetcher.Factory(urls))
    }

    @After
    fun tearDown() {
        loader.shutdown()
        cacheDir.deleteRecursively()
    }

    private fun store(key: String, bytes: Int) {
        val cache = requireNotNull(loader.diskCache)
        val editor = requireNotNull(cache.openEditor(key))
        cache.fileSystem.sink(editor.data).buffer().use { it.write(ByteArray(bytes)) }
        editor.commitAndOpenSnapshot()?.close()
    }

    @Test
    fun `an empty cache weighs nothing`() {
        assertEquals(0L, CoilCoverCacheCleaner(loader).sizeBytes())
    }

    @Test
    fun `the size is what the disk cache holds, and clearing brings it back to zero`() {
        val cleaner = CoilCoverCacheCleaner(loader)
        store("one", 4_000)
        store("two", 6_000)

        assertTrue(cleaner.sizeBytes() >= 10_000L)

        cleaner.clear()

        assertEquals(0L, cleaner.sizeBytes())
    }
}
