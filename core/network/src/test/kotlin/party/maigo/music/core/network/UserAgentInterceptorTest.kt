package party.maigo.music.core.network

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppInfo

class UserAgentInterceptorTest {
    private val userAgent = UserAgent(AppInfo("0.1.0", 1, "16", 36, "debug"))
    private val origins = KnownServerOrigins()
    private val fullForm = "maigo/0.1.0+1 (Android 16; API 36; debug) okhttp/${OkHttp.VERSION}"
    private val shortForm = "maigo/0.1 (Android)"

    private fun client(followRedirects: Boolean = false) = OkHttpClient.Builder()
        .followRedirects(followRedirects)
        .addNetworkInterceptor(UserAgentInterceptor(userAgent, origins))
        .build()

    private fun MockWebServer.baseUrl() = url("/").toString()

    @Test
    fun `unknown origin gets the short form`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().build())
            server.start()
            client().newCall(Request.Builder().url(server.url("/rest/ping")).build()).execute().close()
            assertEquals(shortForm, server.takeRequest().headers["User-Agent"])
        }
    }

    @Test
    fun `registered origin gets the exact full form`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().build())
            server.start()
            origins.setSaved(listOf(server.baseUrl()))
            client().newCall(Request.Builder().url(server.url("/rest/ping")).build()).execute().close()
            assertEquals(fullForm, server.takeRequest().headers["User-Agent"])
        }
    }

    @Test
    fun `origin under validation gets the full form only while it is validated`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().build())
            server.enqueue(MockResponse.Builder().build())
            server.start()
            runBlocking {
                origins.whileValidating(server.baseUrl()) {
                    client().newCall(Request.Builder().url(server.url("/a")).build()).execute().close()
                }
            }
            client().newCall(Request.Builder().url(server.url("/b")).build()).execute().close()
            assertEquals(fullForm, server.takeRequest().headers["User-Agent"])
            assertEquals(shortForm, server.takeRequest().headers["User-Agent"])
        }
    }

    @Test
    fun `same host on another port gets the short form`() {
        MockWebServer().use { registered ->
            MockWebServer().use { other ->
                registered.start()
                other.enqueue(MockResponse.Builder().build())
                other.start()
                origins.setSaved(listOf(registered.baseUrl()))
                client().newCall(Request.Builder().url(other.url("/")).build()).execute().close()
                assertEquals(shortForm, other.takeRequest().headers["User-Agent"])
            }
        }
    }

    @Test
    fun `the caller header is replaced`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().build())
            server.start()
            val request = Request.Builder().url(server.url("/")).header("User-Agent", "custom/9").build()
            client().newCall(request).execute().close()
            assertEquals(shortForm, server.takeRequest().headers["User-Agent"])
        }
    }

    @Test
    fun `a redirect to another origin is recomputed per hop`() {
        MockWebServer().use { registered ->
            MockWebServer().use { target ->
                target.enqueue(MockResponse.Builder().build())
                target.start()
                registered.enqueue(
                    MockResponse.Builder().code(302).addHeader("Location", target.url("/landing").toString()).build()
                )
                registered.start()
                origins.setSaved(listOf(registered.baseUrl()))
                client(followRedirects = true).newCall(Request.Builder().url(registered.url("/go")).build())
                    .execute().close()
                assertEquals(fullForm, registered.takeRequest().headers["User-Agent"])
                assertEquals(shortForm, target.takeRequest().headers["User-Agent"])
            }
        }
    }

    @Test
    fun `full ends with the given stack and shares the prefix`() {
        val exo = userAgent.full("exoplayer", "1.8.0")
        assertTrue(exo.endsWith(" exoplayer/1.8.0"))
        assertEquals(fullForm.substringBeforeLast(' '), exo.substringBeforeLast(' '))
    }

    @Test
    fun `short form keeps major and minor digits only`() {
        fun short(version: String) = UserAgent(AppInfo(version, 9, "16", 36, "release")).short()
        assertEquals("maigo/2.14 (Android)", short("2.14.7-rc1"))
        assertEquals("maigo/1.0 (Android)", short("1"))
        assertEquals("maigo/1.0 (Android)", short("1.0-beta"))
        assertEquals("maigo/1.2 (Android)", short("1.2.3-rc1"))
        assertEquals("maigo/0.0 (Android)", short("dev"))
    }
}
