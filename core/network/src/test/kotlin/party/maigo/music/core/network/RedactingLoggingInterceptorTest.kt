package party.maigo.music.core.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.testing.RecordingLogger

class RedactingLoggingInterceptorTest {
    private val logger = RecordingLogger()
    private val client = OkHttpClient.Builder()
        .addInterceptor(RedactingLoggingInterceptor(logger, SecretRedactor()))
        .build()

    @Test
    fun `logs method, masked host, path and code, never the query`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(200).build())
            server.start()
            val url = server.url("/rest/ping.view?u=bob&t=tok123&s=salt456&v=1.16.1")
            client.newCall(Request.Builder().url(url).build()).execute().close()
            val message = logger.entries.single().message
            assertEquals(
                "GET [server]/rest/ping.view -> 200",
                message
            )
            assertFalse(message.contains(server.hostName))
        }
    }

    @Test
    fun `search text, genre and ids never reach the log`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(200).build())
            server.enqueue(MockResponse.Builder().code(200).build())
            server.start()
            val search = server.url("/rest/search3.view?query=quiet+night&artistCount=3")
            val byGenre = server.url("/rest/getSongsByGenre.view?genre=Dream%20Pop&id=tr-77&albumId=al-9")
            client.newCall(Request.Builder().url(search).build()).execute().close()
            client.newCall(Request.Builder().url(byGenre).build()).execute().close()
            val text = logger.entries.joinToString("\n") { it.message }
            listOf("quiet", "night", "Dream", "Pop", "tr-77", "al-9", "?").forEach {
                assertFalse(text.contains(it), it)
            }
        }
    }

    @Test
    fun `username alias is masked`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(200).build())
            server.start()
            val url = server.url("/rest/ping.view?username=bob&password=pw")
            client.newCall(Request.Builder().url(url).build()).execute().close()
            val message = logger.entries.single().message
            assertFalse(message.contains("bob"))
            assertFalse(message.contains("pw"))
        }
    }

    @Test
    fun `failures log only the exception type`() {
        val url = MockWebServer().use { server ->
            server.start()
            server.url("/rest/ping.view?t=tok123")
        }
        assertThrows(java.io.IOException::class.java) {
            client.newCall(Request.Builder().url(url).build()).execute()
        }
        val message = logger.entries.single().message
        assertFalse(message.contains("tok123"))
        assertFalse(message.contains(url.host))
    }
}
