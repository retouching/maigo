package party.maigo.music.core.network.opensubsonic

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.AlbumListType
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.Extension
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.ScanStatus
import party.maigo.music.core.network.UserAgent
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

class OpenSubsonicCatalogTest {
    private val server = MockWebServer()
    private val logger = RecordingLogger()
    private val origins = KnownServerOrigins()

    @BeforeEach
    fun setUp() {
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private fun client(readTimeoutMs: Long = 5_000): OkHttpClient = NetworkModule.provideOkHttpClient(
        logger,
        SecretRedactor(),
        UserAgent(AppInfo("0.1.0", 1, "16", 36, "debug")),
        origins
    ).newBuilder().readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS).build()

    private fun provider(client: OkHttpClient = client()) = OpenSubsonicProvider(
        client = client,
        json = NetworkModule.provideJson(),
        auth = SubsonicAuth(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        origins = origins
    )

    private val credentials get() = ServerCredentials(server.url("/").toString(), "alice", "sesame-secret")

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/fixtures/opensubsonic/$name")) { "missing $name" }
            .use { it.readBytes().decodeToString() }

    private fun enqueueFixture(name: String) = enqueueJson(fixture(name))

    private fun enqueueJson(body: String, code: Int = 200) {
        server.enqueue(
            MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
        )
    }

    private fun failed(code: Int) =
        """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":$code,"message":"x"}}}"""

    private fun <T> success(result: AppResult<T>): T = (result as AppResult.Success).value

    private fun failure(result: AppResult<*>): DomainError = (result as AppResult.Failure).error

    // ---- Request parameters ----

    @Test
    fun `search for artists sends an empty query, zero counts for the other kinds, offset and size`() = runTest {
        enqueueFixture("search3-artist-0.json")
        provider().searchPage(credentials, CatalogKind.Artist, offset = 500, size = 250)
        val url = server.takeRequest().url
        assertEquals("/rest/search3.view", url.encodedPath)
        assertEquals("", url.queryParameter("query"))
        assertEquals("250", url.queryParameter("artistCount"))
        assertEquals("500", url.queryParameter("artistOffset"))
        assertEquals("0", url.queryParameter("albumCount"))
        assertEquals("0", url.queryParameter("songCount"))
        assertEquals("alice", url.queryParameter("u"))
        assertEquals("1.16.1", url.queryParameter("v"))
        assertEquals("maigo", url.queryParameter("c"))
        assertEquals("json", url.queryParameter("f"))
    }

    @Test
    fun `search for albums and songs targets the right counts`() = runTest {
        enqueueFixture("search3-album-0.json")
        enqueueFixture("search3-song-0.json")
        provider().searchPage(credentials, CatalogKind.Album, offset = 0, size = 500)
        provider().searchPage(credentials, CatalogKind.Song, offset = 1000, size = 500)
        val album = server.takeRequest().url
        assertEquals("500", album.queryParameter("albumCount"))
        assertEquals("0", album.queryParameter("albumOffset"))
        assertEquals("0", album.queryParameter("artistCount"))
        assertEquals("0", album.queryParameter("songCount"))
        val song = server.takeRequest().url
        assertEquals("500", song.queryParameter("songCount"))
        assertEquals("1000", song.queryParameter("songOffset"))
        assertEquals("0", song.queryParameter("artistCount"))
        assertEquals("0", song.queryParameter("albumCount"))
    }

    @Test
    fun `every call authenticates with a fresh salt and a matching token`() = runTest {
        repeat(3) { enqueueFixture("scan-status.json") }
        val provider = provider()
        repeat(3) { provider.scanStatus(credentials) }
        val urls = List(3) { server.takeRequest().url }
        val salts = urls.map { it.queryParameter("s").orEmpty() }
        assertEquals(3, salts.toSet().size)
        for (url in urls) {
            val salt = url.queryParameter("s").orEmpty()
            assertTrue(salt.isNotEmpty())
            assertEquals(SubsonicAuth().token("sesame-secret", salt), url.queryParameter("t"))
            assertNull(url.queryParameter("p"))
        }
    }

    @Test
    fun `each endpoint uses its own path and parameters`() = runTest {
        enqueueFixture("scan-status.json")
        enqueueFixture("extensions.json")
        enqueueFixture("artists.json")
        enqueueFixture("album-list2-0.json")
        enqueueFixture("album.json")
        enqueueFixture("starred.json")
        enqueueFixture("playlists.json")
        enqueueFixture("playlist.json")
        val p = provider()
        p.scanStatus(credentials)
        p.openSubsonicExtensions(credentials)
        p.artistsIndexLastModified(credentials)
        p.albumList(credentials, AlbumListType.AlphabeticalByName, size = 20, offset = 40)
        p.album(credentials, "al-1")
        p.starred(credentials)
        p.playlists(credentials)
        p.playlist(credentials, "pl-1")
        val urls = List(8) { server.takeRequest().url }
        assertEquals(
            listOf(
                "getScanStatus",
                "getOpenSubsonicExtensions",
                "getArtists",
                "getAlbumList2",
                "getAlbum",
                "getStarred2",
                "getPlaylists",
                "getPlaylist"
            ).map { "/rest/$it.view" },
            urls.map { it.encodedPath }
        )
        assertEquals("alphabeticalByName", urls[3].queryParameter("type"))
        assertEquals("20", urls[3].queryParameter("size"))
        assertEquals("40", urls[3].queryParameter("offset"))
        assertEquals("al-1", urls[4].queryParameter("id"))
        assertEquals("pl-1", urls[7].queryParameter("id"))
    }

    @Test
    fun `catalog calls go to the saved base url path`() = runTest {
        enqueueFixture("scan-status.json")
        provider().scanStatus(ServerCredentials(server.url("/navi/").toString(), "alice", "sesame-secret"))
        assertEquals("/navi/rest/getScanStatus.view", server.takeRequest().url.encodedPath)
    }

    // ---- Decoding ----

    @Test
    fun `artist page decodes roles and tolerates absent fields`() = runTest {
        enqueueFixture("search3-artist-0.json")
        val page = success(provider().searchPage(credentials, CatalogKind.Artist, 0, 500))
        assertEquals(3, page.artists.size)
        assertTrue(page.albums.isEmpty())
        assertTrue(page.songs.isEmpty())
        val first = page.artists[0]
        assertEquals("ar-1", first.id)
        assertEquals(listOf("maincredit", "albumartist", "artist"), first.roles)
        assertEquals(2, first.albumCount)
        assertEquals("ar-1_aaaa1111", first.coverArt)
        assertEquals("2026-02-03T04:05:06.987654321Z", page.artists[1].starred)
        val bare = page.artists[2]
        assertNull(bare.coverArt)
        assertTrue(bare.roles.isEmpty())
        assertNull(bare.starred)
    }

    @Test
    fun `album page decodes release date, artists and empty release dates`() = runTest {
        enqueueFixture("search3-album-0.json")
        val page = success(provider().searchPage(credentials, CatalogKind.Album, 0, 500))
        val first = page.albums[0]
        assertEquals(2024, first.releaseDate?.year)
        assertEquals(6, first.releaseDate?.month)
        assertEquals(13, first.releaseDate?.day)
        assertEquals(listOf("Ambient"), first.genres.map { it.name })
        assertEquals("ar-1", first.artists.single().id)
        assertEquals("Aster Vale", first.displayArtist)
        assertEquals(4, first.playCount)
        assertEquals("2026-03-04T05:06:07.890Z", first.played)
        val second = page.albums[1]
        assertTrue(second.isCompilation)
        assertNull(second.releaseDate?.year)
        assertEquals(2, second.artists.size)
        assertEquals(0, second.playCount)
        assertNull(second.starred)
    }

    @Test
    fun `song page decodes roles, replay gain, genres and iso dates`() = runTest {
        enqueueFixture("search3-song-0.json")
        val page = success(provider().searchPage(credentials, CatalogKind.Song, 0, 500))
        assertEquals(3, page.songs.size)
        val first = page.songs[0]
        assertEquals("tr-1", first.id)
        assertEquals("al-1", first.albumId)
        assertEquals(1, first.track)
        assertEquals(1, first.discNumber)
        assertEquals(193, first.duration)
        assertEquals(256, first.bitRate)
        assertEquals(3141592L, first.size)
        assertEquals("m4a", first.suffix)
        assertEquals("audio/mp4", first.contentType)
        assertEquals(8, first.playCount)
        assertEquals("2026-01-02T03:04:05.246813579Z", first.created)
        assertEquals("2026-02-03T04:05:06.987654321Z", first.starred)
        assertEquals(listOf("Ambient", "Drone"), first.genres.map { it.name })
        assertEquals(listOf("ar-1", "ar-2"), first.artists.map { it.id })
        assertEquals(listOf("ar-1"), first.albumArtists.map { it.id })
        assertEquals(-7.3, first.replayGain?.trackGain)
        assertEquals(-6.1, first.replayGain?.albumGain)
        assertEquals(0.95, first.replayGain?.trackPeak)
        assertEquals(0.93, first.replayGain?.albumPeak)
        val second = page.songs[1]
        assertNull(second.replayGain?.trackGain)
        assertEquals("Ambient", second.genre)
        assertTrue(second.genres.isEmpty())
        assertNull(second.discNumber)
        assertNull(second.starred)
        assertEquals(0, second.playCount)
        val bare = page.songs[2]
        assertNull(bare.albumId)
        assertNull(bare.track)
        assertNull(bare.replayGain)
        assertTrue(bare.artists.isEmpty())
    }

    @Test
    fun `short song page and empty search decode to empty lists`() = runTest {
        enqueueFixture("search3-song-500.json")
        enqueueFixture("search3-empty.json")
        val p = provider()
        assertEquals(3, success(p.searchPage(credentials, CatalogKind.Song, 500, 500)).songs.size)
        val empty = success(p.searchPage(credentials, CatalogKind.Song, 0, 500))
        assertTrue(empty.artists.isEmpty() && empty.albums.isEmpty() && empty.songs.isEmpty())
    }

    @Test
    fun `each album list type sends its subsonic value with size and offset`() = runTest {
        repeat(4) { enqueueFixture("album-list2-0.json") }
        val p = provider()
        val types = listOf(
            AlbumListType.AlphabeticalByName to "alphabeticalByName",
            AlbumListType.Recent to "recent",
            AlbumListType.Frequent to "frequent",
            AlbumListType.Newest to "newest"
        )
        types.forEach { (type, _) ->
            assertEquals(listOf("al-1", "al-2"), success(p.albumList(credentials, type, 12, 24)).map { it.id })
        }
        types.forEach { (_, value) ->
            val url = server.takeRequest().url
            assertEquals("/rest/getAlbumList2.view", url.encodedPath)
            assertEquals(value, url.queryParameter("type"))
            assertEquals("12", url.queryParameter("size"))
            assertEquals("24", url.queryParameter("offset"))
        }
    }

    @Test
    fun `album list and album with songs decode`() = runTest {
        enqueueFixture("album-list2-0.json")
        enqueueFixture("album.json")
        val p = provider()
        val albums = success(p.albumList(credentials, AlbumListType.AlphabeticalByName, 500, 0))
        assertEquals(listOf("al-1", "al-2"), albums.map { it.id })
        assertNull(albums[1].releaseDate?.year)
        val album = success(p.album(credentials, "al-1"))
        assertEquals("al-1", album.id)
        assertEquals(2, album.songCount)
        assertEquals(listOf("tr-1", "tr-2"), album.song.map { it.id })
        assertEquals("al-1", album.toAlbumDto().id)
        assertEquals(-7.3, album.song[0].replayGain?.trackGain)
    }

    @Test
    fun `empty starred and empty playlists objects decode to empty lists`() = runTest {
        enqueueFixture("starred-empty.json")
        enqueueFixture("playlists-empty.json")
        val p = provider()
        val starred = success(p.starred(credentials))
        assertTrue(starred.artist.isEmpty() && starred.album.isEmpty() && starred.song.isEmpty())
        assertTrue(success(p.playlists(credentials)).isEmpty())
    }

    @Test
    fun `starred, playlists and playlist decode`() = runTest {
        enqueueFixture("starred.json")
        enqueueFixture("playlists.json")
        enqueueFixture("playlist.json")
        val p = provider()
        val starred = success(p.starred(credentials))
        assertEquals(listOf("ar-2"), starred.artist.map { it.id })
        assertEquals(listOf("al-1"), starred.album.map { it.id })
        assertEquals(listOf("tr-1"), starred.song.map { it.id })
        val playlists = success(p.playlists(credentials))
        assertEquals(listOf("pl-1", "pl-2"), playlists.map { it.id })
        assertEquals(2, playlists[0].songCount)
        assertEquals("invented-user", playlists[0].owner)
        assertEquals("2026-04-02T11:12:13.271828182Z", playlists[0].changed)
        assertFalse(playlists[0].public)
        val playlist = success(p.playlist(credentials, "pl-1"))
        assertTrue(playlist.public)
        assertEquals(listOf("tr-1", "tr-2"), playlist.entry.map { it.id })
    }

    @Test
    fun `scan status and extensions decode`() = runTest {
        enqueueFixture("scan-status.json")
        enqueueFixture("extensions.json")
        enqueueFixture("artists.json")
        val p = provider()
        assertEquals(
            ScanStatus(scanning = false, count = 42, lastScanMs = 1_768_464_000_123L),
            success(p.scanStatus(credentials))
        )
        assertEquals(
            listOf(Extension("formPost", listOf(1)), Extension("songLyrics", listOf(1, 2))),
            success(p.openSubsonicExtensions(credentials))
        )
        assertEquals(1768464000456L, success(p.artistsIndexLastModified(credentials)))
    }

    @Test
    fun `path, comment and artist image url are never decoded`() = runTest {
        val forbidden = setOf("path", "comment", "artistImageUrl")
        for (type in listOf(SongDto::class, AlbumDto::class, ArtistDto::class, PlaylistDto::class)) {
            assertTrue(type.java.declaredFields.none { it.name in forbidden }, "${type.simpleName} declares one")
        }
        enqueueFixture("search3-song-0.json")
        enqueueFixture("search3-artist-0.json")
        val p = provider()
        val songs = success(p.searchPage(credentials, CatalogKind.Song, 0, 500)).songs
        val artists = success(p.searchPage(credentials, CatalogKind.Artist, 0, 500)).artists
        val text = (songs + artists).joinToString { it.toString() }
        assertFalse(text.contains("/invented/music"))
        assertFalse(text.contains("private"))
        assertFalse(text.contains("token-one"))
    }

    // ---- Errors ----

    @Test
    fun `scan status is null when the endpoint does not exist`() = runTest {
        enqueueJson(failed(70))
        enqueueJson(failed(0))
        val p = provider()
        assertNull(success(p.scanStatus(credentials)))
        assertNull(success(p.scanStatus(credentials)))
    }

    @Test
    fun `scan status without a last scan has no timestamp`() = runTest {
        enqueueJson(
            """{"subsonic-response":{"status":"ok","version":"1.16.1","scanStatus":{"scanning":true,"count":3}}}"""
        )
        assertEquals(ScanStatus(true, 3, null), success(provider().scanStatus(credentials)))
    }

    @Test
    fun `extensions are empty when the endpoint does not exist or lists none`() = runTest {
        enqueueJson(failed(70))
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
        val p = provider()
        assertTrue(success(p.openSubsonicExtensions(credentials)).isEmpty())
        assertTrue(success(p.openSubsonicExtensions(credentials)).isEmpty())
    }

    @Test
    fun `artists last modified is null when absent or unsupported`() = runTest {
        enqueueJson("""{"subsonic-response":{"status":"ok","version":"1.16.1","artists":{"index":[]}}}""")
        enqueueJson(failed(70))
        val p = provider()
        assertNull(success(p.artistsIndexLastModified(credentials)))
        assertNull(success(p.artistsIndexLastModified(credentials)))
    }

    @Test
    fun `subsonic codes 40, 41, 50 and 70 are mapped`() = runTest {
        enqueueJson(failed(40))
        enqueueJson(failed(50))
        enqueueJson(failed(41))
        enqueueJson(failed(70))
        enqueueJson(failed(10))
        val p = provider()
        assertEquals(DomainError.Unauthorized, failure(p.starred(credentials)))
        assertEquals(DomainError.Forbidden, failure(p.starred(credentials)))
        assertEquals(DomainError.ServerError(41), failure(p.starred(credentials)))
        assertEquals(DomainError.NotFound, failure(p.album(credentials, "gone")))
        assertEquals(DomainError.ServerError(10), failure(p.playlists(credentials)))
    }

    @Test
    fun `http errors and garbage are mapped without crashing`() = runTest {
        enqueueJson("<html>nope</html>", code = 502)
        enqueueJson("not json at all")
        enqueueJson("""{"subsonic-response":{"status":"ok"}}""", code = 200)
        val p = provider()
        assertEquals(DomainError.ServerError(502), failure(p.starred(credentials)))
        assertEquals(DomainError.UnsupportedServer, failure(p.starred(credentials)))
        assertEquals(Starred2Dto(), success(p.starred(credentials)))
    }

    @Test
    fun `a redirect is an error and is never followed`() = runTest {
        server.enqueue(
            MockResponse.Builder().code(302).addHeader("Location", server.url("/elsewhere").toString()).build()
        )
        assertEquals(DomainError.RedirectNotFollowed, failure(provider().starred(credentials)))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `an invalid base url fails without a request`() = runTest {
        val result = provider().starred(ServerCredentials("not a url", "alice", "pw"))
        assertEquals(DomainError.InvalidUrl, failure(result))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a transport failure is mapped`() = runTest {
        server.close()
        assertEquals(DomainError.Unreachable, failure(provider().starred(credentials)))
    }

    // ---- Size cap ----

    private fun bigBody(bytes: Int): String {
        val filler = "x".repeat(1024)
        return buildString(bytes + 200) {
            append("""{"subsonic-response":{"status":"ok","version":"1.16.1","starred2":{"song":[""")
            var first = true
            while (length < bytes) {
                if (!first) append(',')
                first = false
                append("""{"id":"t","title":"$filler"}""")
            }
            append("]}}}")
        }
    }

    @Test
    fun `a response above 8 MiB is a clean error`() = runTest {
        enqueueJson(bigBody(9 shl 20))
        assertEquals(DomainError.ServerError(null), failure(provider().starred(credentials)))
    }

    @Test
    fun `a streamed response above 8 MiB without a length is a clean error`() = runTest {
        // Chunked transfer: no Content-Length, so the cap must stop the read itself.
        server.enqueue(
            MockResponse.Builder().chunkedBody(bigBody(9 shl 20), 64 * 1024).build()
        )
        assertEquals(DomainError.ServerError(null), failure(provider().starred(credentials)))
    }

    @Test
    fun `a response of several MiB under the cap decodes`() = runTest {
        enqueueJson(bigBody(5 shl 20))
        val starred = success(provider().starred(credentials))
        assertTrue(starred.song.size > 4000)
    }

    // ---- Cancellation and logs ----

    @Test
    fun `cancelling the coroutine cancels the catalog call`() = runTest {
        server.enqueue(MockResponse.Builder().body("{}").bodyDelay(10, TimeUnit.SECONDS).build())
        val client = client(readTimeoutMs = 20_000)
        withContext(Dispatchers.Default) {
            val job = launch(start = CoroutineStart.DEFAULT) { provider(client).starred(credentials) }
            awaitUntil { server.requestCount == 1 && client.dispatcher.runningCallsCount() == 1 }
            job.cancel()
            awaitUntil { client.dispatcher.runningCallsCount() == 0 }
            job.join()
        }
    }

    @Test
    fun `cancelling before the response headers also cancels the call`() = runTest {
        server.enqueue(MockResponse.Builder().body("{}").headersDelay(10, TimeUnit.SECONDS).build())
        val client = client(readTimeoutMs = 20_000)
        withContext(Dispatchers.Default) {
            val job = launch(start = CoroutineStart.DEFAULT) { provider(client).starred(credentials) }
            awaitUntil { server.requestCount == 1 && client.dispatcher.runningCallsCount() == 1 }
            job.cancel()
            awaitUntil { client.dispatcher.runningCallsCount() == 0 }
            job.join()
        }
    }

    @Test
    fun `iso dates with a z or an offset become epoch milliseconds, other text is null`() {
        assertEquals(1_768_464_000_123L, parseIsoMillis("2026-01-15T08:00:00.123456789Z"))
        assertEquals(1_768_464_000_000L, parseIsoMillis("2026-01-15T08:00:00Z"))
        assertEquals(1_768_464_000_000L, parseIsoMillis("2026-01-15T09:00:00+01:00"))
        assertEquals(1_768_464_000_500L, parseIsoMillis("2026-01-15T09:00:00.5+01:00"))
        assertNull(parseIsoMillis("yesterday"))
        assertNull(parseIsoMillis(""))
    }

    @Test
    fun `logs contain no name, token or catalog data`() = runTest {
        enqueueFixture("search3-song-0.json")
        provider().searchPage(credentials, CatalogKind.Song, 0, 500)
        val request = server.takeRequest()
        val text = logger.entries.joinToString("\n") { it.message + (it.throwable?.toString().orEmpty()) }
        assertTrue(text.contains("/rest/search3.view"))
        for (secret in listOf(
            "alice",
            "sesame-secret",
            request.url.queryParameter("t").orEmpty(),
            request.url.queryParameter("s").orEmpty(),
            server.hostName,
            "Aster Vale",
            "Opening"
        )) {
            assertFalse(text.contains(secret), "log leaks $secret")
        }
        assertNotEquals(0, logger.entries.size)
    }

    private fun awaitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "condition not reached in time" }
            Thread.sleep(20)
        }
    }
}
