package party.maigo.music.cover

import android.content.Context
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.Options
import coil3.size.Size
import java.io.File
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.data.cover.CoverArtUrls
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.UserAgent
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.network.opensubsonic.OpenSubsonicProvider
import party.maigo.music.core.network.opensubsonic.SubsonicAuth
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider
import party.maigo.music.fakes.FakeServerRepository

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverFetcherTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val server = MockWebServer()
    private val servers = FakeServerRepository()
    private val cover = CoverArt("s1", "al-1")
    private val origins = KnownServerOrigins()
    private lateinit var cacheDir: File

    private val png = Base64.getDecoder()
        .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==")

    @Before
    fun setUp() {
        cacheDir = File(context.cacheDir, "covers").apply { deleteRecursively() }
        server.start()
        servers.credentialsResult = AppResult.Success(
            ServerCredentials(server.url("/").toString().trimEnd('/'), "alice", "sesame-secret")
        )
    }

    @After
    fun tearDown() {
        server.close()
        cacheDir.deleteRecursively()
    }

    private fun urls() = CoverArtUrls(
        servers,
        OpenSubsonicProvider(
            client = OkHttpClient(),
            json = NetworkModule.provideJson(),
            auth = SubsonicAuth(),
            dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
            origins = KnownServerOrigins()
        )
    )

    /** The real image loader of the app, on the real OkHttp client of `:core:network`. */
    private fun loader(urls: CoverArtUrls = urls()): ImageLoader =
        CoilModule.provideImageLoader(context, client(), CoverFetcher.Factory(urls))

    private fun client(): OkHttpClient {
        origins.setSaved(listOf(server.url("/").toString()))
        val appInfo = AppInfo("0.1.0", 1, "17", 37, "debug")
        return NetworkModule.provideOkHttpClient(RecordingLogger(), SecretRedactor(), UserAgent(appInfo), origins)
    }

    private fun request(sizePx: Int = 240) = ImageRequest.Builder(context)
        .data(cover)
        .size(sizePx)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .coroutineContext(Dispatchers.Default)
        .build()

    private fun serveCover() = server.enqueue(
        MockResponse.Builder()
            .body(Buffer().write(png))
            .addHeader("Content-Type", "image/png")
            .addHeader("Cache-Control", "public, max-age=3600")
            .build()
    )

    private fun load(loader: ImageLoader, request: ImageRequest) = runBlocking(Dispatchers.Default) {
        loader.execute(request)
    }

    private fun assertLoaded(result: ImageResult) {
        if (result is ErrorResult) throw AssertionError("load failed", result.throwable)
    }

    private fun recordedUrl(): HttpUrl = checkNotNull(server.takeRequest().url)

    @Test
    fun `the key holds the server, the cover and the size, never an auth parameter`() {
        val options = Options(context, size = Size(240, 240))
        val key = checkNotNull(CoverKeyer().key(cover, options))

        assertEquals("s1/al-1/240", key)
        listOf("t=", "s=", "u=").forEach { assertFalse(key.contains(it)) }
    }

    @Test
    fun `the size comes from the request and falls back when it is not set`() {
        val keyer = CoverKeyer()

        assertEquals("s1/al-1/96", keyer.key(cover, Options(context, size = Size(96, 64))))
        assertEquals("s1/al-1/512", keyer.key(cover, Options(context, size = Size.ORIGINAL)))
    }

    @Test
    fun `the server request carries the auth and the requested size`() {
        serveCover()

        assertLoaded(load(loader(), request(240)))

        val url = recordedUrl()
        assertEquals("/rest/getCoverArt.view", url.encodedPath)
        assertEquals("al-1", url.queryParameter("id"))
        assertEquals("240", url.queryParameter("size"))
        assertEquals("alice", url.queryParameter("u"))
        assertTrue(url.queryParameter("t").orEmpty().isNotEmpty())
        assertTrue(url.queryParameter("s").orEmpty().isNotEmpty())
    }

    @Test
    fun `the server saved as an origin receives the full user agent`() {
        serveCover()

        assertLoaded(load(loader(), request()))

        val agent = checkNotNull(server.takeRequest().headers["User-Agent"])
        assertTrue(agent, agent.startsWith("maigo/0.1.0+1 (Android 17; API 37; debug) okhttp/"))
    }

    @Test
    fun `the app image loader has one network fetcher and it is ours`() {
        val factories = loader().components.fetcherFactories.map { it.first }

        assertEquals(1, factories.count { it.javaClass.name.contains("NetworkFetcher") })
        assertEquals(1, factories.count { it is CoverFetcher.Factory })
    }

    @Test
    fun `the disk cache holds no token, salt or user in a file name or the journal`() {
        serveCover()
        assertLoaded(load(loader(), request()))
        val url = recordedUrl()
        val secrets = listOf("t", "s", "u").map { checkNotNull(url.queryParameter(it)) }

        val files = cacheDir.walkTopDown().filter { it.isFile }.toList()
        assertTrue("the cover was not cached", files.any { it.length() > 0 })
        files.forEach { file ->
            secrets.forEach { secret ->
                assertFalse(file.name.contains(secret))
                if (file.name.startsWith("journal")) assertFalse(file.readText().contains(secret))
            }
            assertFalse(file.name.contains("getCoverArt"))
        }
    }

    @Test
    fun `a cover cached on disk is served without a new server request, whatever the new salt`() {
        serveCover()
        val loader = loader()
        assertLoaded(load(loader, request(240)))
        assertLoaded(load(loader, request(240)))

        assertEquals(1, server.requestCount)
    }

    @Test
    fun `another size is another cache entry`() {
        serveCover()
        serveCover()
        val loader = loader()
        load(loader, request(240))
        load(loader, request(480))

        assertEquals(2, server.requestCount)
    }

    @Test
    fun `no url means an error result and no server request`() {
        servers.credentialsResult = AppResult.Failure(DomainError.StorageError)

        assertTrue(load(loader(), request()) is ErrorResult)
        assertEquals(0, server.requestCount)
    }
}
