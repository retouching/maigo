package party.maigo.music.core.data.cover

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.fakes.FakeCredentialsServerRepository
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.CoverArt

@OptIn(ExperimentalCoroutinesApi::class)
class CoverArtUrlsTest {
    private val servers = FakeCredentialsServerRepository()

    private val urls = CoverArtUrls(servers, FakeMusicProvider())
    private val cover = CoverArt("s1", "al-1")

    @Test
    fun `url is built for the cover id and the requested size`() = runTest {
        val url = checkNotNull(urls.url(cover, 240)).toHttpUrl()

        assertEquals("host.example", url.host)
        assertEquals("al-1", url.queryParameter("id"))
        assertEquals("240", url.queryParameter("size"))
    }

    @Test
    fun `credentials are read once per server`() = runTest {
        urls.url(cover, 100)
        urls.url(CoverArt("s1", "al-2"), 200)
        assertEquals(1, servers.credentialReads)

        urls.url(CoverArt("s2", "al-1"), 100)
        assertEquals(2, servers.credentialReads)
    }

    @Test
    fun `concurrent requests all get a url`() = runTest {
        val all = (1..20).map { async { urls.url(CoverArt("s1", "al-$it"), 100) } }.awaitAll()

        all.forEach { assertNotNull(it) }
    }

    @Test
    fun `parallel requests share one credentials read`() = runTest(UnconfinedTestDispatcher()) {
        val release = CompletableDeferred<Unit>()
        servers.gate = release
        val all = (1..20).map { async { urls.url(CoverArt("s1", "al-$it"), 100) } }

        release.complete(Unit)

        all.awaitAll().forEach { assertNotNull(it) }
        assertEquals(1, servers.credentialReads)
    }

    @Test
    fun `clear forgets the cached credentials`() = runTest {
        urls.url(cover, 100)
        urls.clear()
        urls.url(cover, 100)

        assertEquals(2, servers.credentialReads)
    }

    @Test
    fun `a clear during a read keeps the stale credentials out of the cache`() = runTest(UnconfinedTestDispatcher()) {
        val release = CompletableDeferred<Unit>()
        servers.gate = release
        val pending = async { urls.url(cover, 100) }

        urls.clear()
        release.complete(Unit)
        pending.await()
        urls.url(cover, 100)

        assertEquals(2, servers.credentialReads)
    }

    @Test
    fun `unreadable credentials give no url and are not cached`() = runTest {
        servers.result = AppResult.Failure(DomainError.StorageError)
        assertNull(urls.url(cover, 100))

        servers.result = AppResult.Success(ServerCredentials("https://host.example", "user", "pass"))
        assertNotNull(urls.url(cover, 100))
        assertEquals(2, servers.credentialReads)
    }

    @Test
    fun `an invalid base url gives no url`() = runTest {
        servers.result = AppResult.Success(ServerCredentials("not a url", "user", "pass"))

        assertNull(urls.url(cover, 100))
    }
}
