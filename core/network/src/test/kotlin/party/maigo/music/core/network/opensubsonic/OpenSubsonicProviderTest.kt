package party.maigo.music.core.network.opensubsonic

import java.net.InetAddress
import java.net.ServerSocket
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.PingResult
import party.maigo.music.core.network.UserAgent
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

class OpenSubsonicProviderTest {
    private val server = MockWebServer()
    private val logger = RecordingLogger()

    @BeforeEach
    fun setUp() {
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private val origins = KnownServerOrigins()

    private fun client(readTimeoutMs: Long = 5_000): OkHttpClient = NetworkModule.provideOkHttpClient(
        logger,
        SecretRedactor(),
        UserAgent(AppInfo("0.1.0", 1, "16", 36, "debug")),
        origins
    ).newBuilder()
        .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .build()

    private fun provider(client: OkHttpClient = client()) = OpenSubsonicProvider(
        client = client,
        json = NetworkModule.provideJson(),
        auth = SubsonicAuth(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        origins = origins
    )

    private fun credentials(path: String = "/") =
        ServerCredentials(server.url(path).toString(), "alice", "sesame-secret")

    private fun enqueueJson(body: String, code: Int = 200) {
        server.enqueue(
            MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
        )
    }

    private fun failure(result: AppResult<PingResult>): DomainError = (result as AppResult.Failure).error

    @Test
    fun `navidrome ping returns identity`() = runTest {
        enqueueJson(
            """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome",
            "serverVersion":"0.55.0","openSubsonic":true}}"""
        )
        val result = provider().ping(credentials())
        assertEquals(
            AppResult.Success(PingResult(ServerInfo("navidrome", "0.55.0", "1.16.1", true), credentials().baseUrl)),
            result
        )
        val request = server.takeRequest()
        assertEquals("/rest/ping.view", request.url.encodedPath)
        assertEquals("alice", request.url.queryParameter("u"))
        assertEquals("1.16.1", request.url.queryParameter("v"))
        assertEquals("maigo", request.url.queryParameter("c"))
        assertEquals("json", request.url.queryParameter("f"))
        val salt = request.url.queryParameter("s").orEmpty()
        assertEquals(SubsonicAuth().token("sesame-secret", salt), request.url.queryParameter("t"))
        assertFalse(request.url.queryParameterNames.contains("p"))
    }

    @Test
    fun `classic subsonic ping has no type nor openSubsonic`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.15.0"}}""")
        assertEquals(
            AppResult.Success(PingResult(ServerInfo(null, null, "1.15.0", false), credentials().baseUrl)),
            provider().ping(credentials())
        )
    }

    @Test
    fun `base url path is kept`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
        provider().ping(credentials("/navidrome"))
        assertEquals("/navidrome/rest/ping.view", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `trailing slash does not double the separator`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
        provider().ping(credentials("/navidrome/"))
        assertEquals("/navidrome/rest/ping.view", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `api error codes are mapped`() = runTest {
        val expected = mapOf(
            40 to DomainError.Unauthorized,
            // Token authentication unsupported: retyping the password does not help, so it never reads as rejected.
            41 to DomainError.ServerError(41),
            50 to DomainError.ServerError(50),
            20 to DomainError.UnsupportedServer,
            30 to DomainError.ServerTooOld,
            0 to DomainError.ServerError(0)
        )
        for ((code, error) in expected) {
            enqueueJson(
                """{"subsonic-response":{"status":"failed","version":"1.16.1",
                "error":{"code":$code,"message":"x"}}}"""
            )
            assertEquals(error, failure(provider().ping(credentials())), "code $code")
        }
    }

    @Test
    fun `html page is an unsupported server`() = runTest {
        enqueueJson("<html><body>Hello</body></html>")
        assertEquals(DomainError.UnsupportedServer, failure(provider().ping(credentials())))
    }

    @Test
    fun `json without subsonic response is an unsupported server`() = runTest {
        enqueueJson("""{"hello":"world"}""")
        assertEquals(DomainError.UnsupportedServer, failure(provider().ping(credentials())))
    }

    @Test
    fun `http 404 is an unsupported server`() = runTest {
        enqueueJson("{}", code = 404)
        assertEquals(DomainError.UnsupportedServer, failure(provider().ping(credentials())))
    }

    @Test
    fun `slow body times out`() = runTest {
        server.enqueue(
            MockResponse.Builder().body("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
                .bodyDelay(2, TimeUnit.SECONDS).build()
        )
        assertEquals(DomainError.Timeout, failure(provider(client(readTimeoutMs = 300)).ping(credentials())))
    }

    @Test
    fun `refused connection is unreachable`() = runTest {
        val creds = credentials()
        server.close()
        assertEquals(DomainError.Unreachable, failure(provider().ping(creds)))
    }

    @Test
    fun `dropped connection is unreachable`() = runTest {
        server.enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
        assertEquals(DomainError.Unreachable, failure(provider().ping(credentials())))
    }

    @Test
    fun `invalid url is rejected`() = runTest {
        for (input in listOf("not a url", "http://", "ftp://example.org", "")) {
            val result = provider().ping(ServerCredentials(input, "alice", "pw"))
            assertEquals(DomainError.InvalidUrl, failure(result), input)
        }
    }

    @Test
    fun `logs never contain secrets or the host`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
        provider().ping(credentials())
        val request = server.takeRequest()
        val text = logger.entries.joinToString("\n") { it.message }
        assertTrue(text.contains("/rest/ping.view"))
        assertTrue(text.contains("200"))
        for (secret in listOf(
            "alice",
            "sesame-secret",
            request.url.queryParameter("t").orEmpty(),
            request.url.queryParameter("s").orEmpty(),
            server.hostName
        )) {
            assertFalse(text.contains(secret), "log leaks $secret")
        }
    }

    /** Starts an HTTPS server certified for [san]; returns it with the certificates a client must trust. */
    private fun httpsServer(san: String): Pair<MockWebServer, HandshakeCertificates> {
        val held = HeldCertificate.Builder().addSubjectAlternativeName(san).build()
        val serverCerts = HandshakeCertificates.Builder().heldCertificate(held).build()
        val https = MockWebServer()
        https.useHttps(serverCerts.sslSocketFactory())
        https.start()
        return https to HandshakeCertificates.Builder().addTrustedCertificate(held.certificate).build()
    }

    @Test
    fun `untrusted certificate is reported`() = runTest {
        val (https, _) = httpsServer(server.hostName)
        https.use {
            val result = provider().ping(ServerCredentials(it.url("/").toString(), "alice", "pw"))
            assertEquals(DomainError.UntrustedCertificate, failure(result))
        }
    }

    @Test
    fun `hostname mismatch is an untrusted certificate`() = runTest {
        val (https, clientCerts) = httpsServer("other.invalid")
        https.use {
            val client = client().newBuilder()
                .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
                .build()
            val result = provider(client).ping(ServerCredentials(it.url("/").toString(), "alice", "pw"))
            assertEquals(DomainError.UntrustedCertificate, failure(result))
        }
    }

    @Test
    fun `https spoken to a plain http server is an unsupported server`() = runTest {
        // A plain server answering the TLS hello with an HTTP error, like Navidrome or a proxy does.
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { plain ->
            val worker = thread(isDaemon = true) {
                runCatching {
                    plain.accept().use { socket ->
                        drain(socket)
                        socket.getOutputStream().write(
                            "HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n".toByteArray()
                        )
                    }
                }
            }
            val result = provider().ping(ServerCredentials("https://127.0.0.1:${plain.localPort}", "alice", "pw"))
            worker.join()
            assertEquals(DomainError.UnsupportedServer, failure(result))
        }
    }

    /** Reads until the client stops sending (a split ClientHello arrives whole), so closing never resets. */
    private fun drain(socket: java.net.Socket) {
        socket.soTimeout = 300
        val buffer = ByteArray(1024)
        try {
            while (socket.getInputStream().read(buffer) >= 0) {
                // keep reading
            }
        } catch (_: java.net.SocketTimeoutException) {
            // the client is now waiting for our answer
        }
    }

    @Test
    fun `a tls error after the handshake is not an unsupported server`() = runTest {
        val late = client().newBuilder()
            .addNetworkInterceptor { throw javax.net.ssl.SSLException("connection lost after the handshake") }
            .build()
        enqueueJson(okBody)
        assertEquals(DomainError.Unreachable, failure(provider(late).ping(credentials())))
    }

    @Test
    fun `a silent server is a timeout`() = runTest {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { silent ->
            val held = mutableListOf<java.net.Socket>()
            val worker = thread(isDaemon = true) { runCatching { held += silent.accept() } }
            val result = provider(client(readTimeoutMs = 300))
                .ping(ServerCredentials("http://127.0.0.1:${silent.localPort}", "alice", "pw"))
            worker.join()
            held.forEach { it.close() }
            assertEquals(DomainError.Timeout, failure(result))
        }
    }

    @Test
    fun `unknown host is unreachable`() = runTest {
        val client = client().newBuilder().dns { throw UnknownHostException("nope") }.build()
        val result = provider(client).ping(ServerCredentials("http://nowhere.invalid/", "alice", "pw"))
        assertEquals(DomainError.Unreachable, failure(result))
    }

    private fun redirect(location: String, code: Int = 302) {
        server.enqueue(MockResponse.Builder().code(code).addHeader("Location", location).build())
    }

    private val okBody = """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome"}}"""

    /** A client that trusts [clientCerts], with the shared [origins]. */
    private fun trustingClient(clientCerts: HandshakeCertificates) = client().newBuilder()
        .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
        .build()

    private fun httpsFor(https: MockWebServer, path: String = "/rest/ping.view", query: String = "") =
        "https://${https.hostName}:${https.port}$path$query"

    @Test
    fun `redirect to another path is not followed`() = runTest {
        redirect("/elsewhere")
        assertEquals(DomainError.RedirectNotFollowed, failure(provider().ping(credentials())))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `redirect without a location is not followed`() = runTest {
        server.enqueue(MockResponse.Builder().code(301).build())
        assertEquals(DomainError.RedirectNotFollowed, failure(provider().ping(credentials())))
    }

    @Test
    fun `every redirect status other than an upgrade is refused`() = runTest {
        for (code in listOf(300, 303, 305)) {
            redirect("/elsewhere", code)
            assertEquals(DomainError.RedirectNotFollowed, failure(provider().ping(credentials())), "code $code")
        }
    }

    @Test
    fun `http to https on the same host is followed once and returns the https base url`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            for (code in listOf(301, 302, 307, 308)) {
                redirect(httpsFor(it), code)
                enqueueHttps(it, okBody)
                val result = provider(trustingClient(clientCerts)).ping(credentials())
                val expected = "https://${it.hostName}:${it.port}"
                assertEquals(
                    AppResult.Success(PingResult(ServerInfo("navidrome", null, "1.16.1", false), expected)),
                    result,
                    "code $code"
                )
            }
            assertEquals(4, it.requestCount)
        }
    }

    @Test
    fun `an upgrade keeps the base path`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            redirect(httpsFor(it, "/navidrome/rest/ping.view"))
            enqueueHttps(it, okBody)
            val result = provider(trustingClient(clientCerts)).ping(credentials("/navidrome"))
            assertEquals("https://${it.hostName}:${it.port}/navidrome", (result as AppResult.Success).value.baseUrl)
            assertEquals("/navidrome/rest/ping.view", it.takeRequest().url.encodedPath)
        }
    }

    @Test
    fun `the query of the location is ignored and the retry carries a fresh salt`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            redirect(httpsFor(it, query = "?u=evil&t=stolen&s=fixed&extra=1"))
            enqueueHttps(it, okBody)
            provider(trustingClient(clientCerts)).ping(credentials())
            val first = server.takeRequest().url
            val second = it.takeRequest().url
            assertEquals("alice", second.queryParameter("u"))
            assertEquals(null, second.queryParameter("extra"))
            assertNotEquals(first.queryParameter("s"), second.queryParameter("s"))
            assertNotEquals("fixed", second.queryParameter("s"))
            val salt = second.queryParameter("s").orEmpty()
            assertEquals(SubsonicAuth().token("sesame-secret", salt), second.queryParameter("t"))
        }
    }

    @Test
    fun `the https origin gets the full user agent during the retry`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            redirect(httpsFor(it))
            enqueueHttps(it, okBody)
            val client = trustingClient(clientCerts)
            provider(client).ping(credentials())
            assertTrue(it.takeRequest().headers["User-Agent"].orEmpty().contains("Android 16; API 36; debug"))
            assertFalse(origins.contains(it.url("/")))
        }
    }

    @Test
    fun `redirect to another host is not followed`() = runTest {
        val (https, clientCerts) = httpsServer("other.invalid")
        https.use {
            redirect("https://other.invalid:${it.port}/rest/ping.view")
            val result = provider(trustingClient(clientCerts)).ping(credentials())
            assertEquals(DomainError.RedirectNotFollowed, failure(result))
            assertEquals(0, it.requestCount)
        }
    }

    @Test
    fun `redirect to another path over https is not followed`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            redirect(httpsFor(it, "/other/rest/ping.view"))
            val result = provider(trustingClient(clientCerts)).ping(credentials())
            assertEquals(DomainError.RedirectNotFollowed, failure(result))
            assertEquals(0, it.requestCount)
        }
    }

    @Test
    fun `https to http is refused`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            it.enqueue(
                MockResponse.Builder().code(302)
                    .addHeader("Location", "http://${server.hostName}:${server.port}/rest/ping.view").build()
            )
            val result = provider(trustingClient(clientCerts)).ping(ServerCredentials(it.url("/").toString(), "a", "b"))
            assertEquals(DomainError.RedirectNotFollowed, failure(result))
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `a second hop is refused`() = runTest {
        val (https, clientCerts) = httpsServer(server.hostName)
        https.use {
            redirect(httpsFor(it))
            it.enqueue(
                MockResponse.Builder().code(302).addHeader("Location", httpsFor(it, "/rest/ping.view")).build()
            )
            val result = provider(trustingClient(clientCerts)).ping(credentials())
            assertEquals(DomainError.RedirectNotFollowed, failure(result))
            assertEquals(1, it.requestCount)
        }
    }

    private fun enqueueHttps(https: MockWebServer, body: String) {
        https.enqueue(
            MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build()
        )
    }

    @Test
    fun `oversized body is an unsupported server`() = runTest {
        val padding = "a".repeat(2 shl 20)
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1"},"padding":"$padding"}""")
        assertEquals(DomainError.UnsupportedServer, failure(provider().ping(credentials())))
    }

    @Test
    fun `null openSubsonic is tolerated and missing status is not`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1","openSubsonic":null}}""")
        assertEquals(
            AppResult.Success(PingResult(ServerInfo(null, null, "1.16.1", false), credentials().baseUrl)),
            provider().ping(credentials())
        )
        enqueueJson("""{"subsonic-response":{"version":"1.16.1"}}""")
        assertEquals(DomainError.UnsupportedServer, failure(provider().ping(credentials())))
    }

    @Test
    fun `cancelling the coroutine cancels the http call`() = runTest {
        server.enqueue(
            MockResponse.Builder().body("{}").bodyDelay(10, TimeUnit.SECONDS).build()
        )
        val client = client(readTimeoutMs = 20_000)
        withContext(Dispatchers.Default) {
            val job = launch(start = CoroutineStart.DEFAULT) { provider(client).ping(credentials()) }
            awaitUntil { server.requestCount == 1 && client.dispatcher.runningCallsCount() == 1 }
            job.cancel()
            awaitUntil { client.dispatcher.runningCallsCount() == 0 }
            job.join()
        }
    }

    private fun awaitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "condition not reached in time" }
            Thread.sleep(20)
        }
    }
}
