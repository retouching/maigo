package party.maigo.music.core.network.opensubsonic

import kotlinx.coroutines.Dispatchers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.testing.TestDispatcherProvider

class CoverArtUrlTest {
    private val credentials = ServerCredentials("https://music.example.org/navi", "alice", "sesame-secret")

    private fun provider() = OpenSubsonicProvider(
        client = OkHttpClient(),
        json = NetworkModule.provideJson(),
        auth = SubsonicAuth(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        origins = KnownServerOrigins()
    )

    private fun url(id: String = "al-1", size: Int = 64) = checkNotNull(provider().coverArtUrl(credentials, id, size))

    @Test
    fun `url targets the saved host with id and size`() {
        val url = url("al/1 é&x", 300).toHttpUrl()
        assertEquals("music.example.org", url.host)
        assertEquals("/navi/rest/getCoverArt.view", url.encodedPath)
        assertEquals("al/1 é&x", url.queryParameter("id"))
        assertEquals("300", url.queryParameter("size"))
        assertEquals("alice", url.queryParameter("u"))
        assertEquals("1.16.1", url.queryParameter("v"))
        assertEquals("maigo", url.queryParameter("c"))
    }

    @Test
    fun `id is percent encoded`() {
        assertTrue(url("a b&c", 64).contains("id=a%20b%26c"))
    }

    @Test
    fun `token is the md5 of password and salt, changes on every call and never carries the password`() {
        val provider = provider()
        val rawFirst = checkNotNull(provider.coverArtUrl(credentials, "al-1", 64))
        val first = rawFirst.toHttpUrl()
        val second = checkNotNull(provider.coverArtUrl(credentials, "al-1", 64)).toHttpUrl()
        val salt = checkNotNull(first.queryParameter("s"))
        assertEquals(SubsonicAuth().token("sesame-secret", salt), first.queryParameter("t"))
        assertFalse(rawFirst.contains("sesame-secret"))
        assertNotEquals(first.queryParameter("t"), second.queryParameter("t"))
        assertNotEquals(salt, second.queryParameter("s"))
    }

    @Test
    fun `an invalid base url gives null`() {
        assertNull(provider().coverArtUrl(ServerCredentials("not a url", "a", "b"), "al-1", 64))
    }
}
