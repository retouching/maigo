package party.maigo.music.core.network.opensubsonic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.StarKind
import party.maigo.music.core.network.UserAgent
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

/** The artist, genre, search, typed album list and favorites calls, against a MockWebServer. */
class OpenSubsonicNavigationCallsTest {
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

    private fun client(): OkHttpClient = NetworkModule.provideOkHttpClient(
        logger,
        SecretRedactor(),
        UserAgent(AppInfo("0.1.0", 1, "16", 36, "debug")),
        origins
    )

    private fun provider() = OpenSubsonicProvider(
        client = client(),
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

    private fun ok(payload: String) = """{"subsonic-response":{"status":"ok","version":"1.16.1",$payload}}"""

    @Test
    fun `every album list query sends its subsonic type and its own parameters`() = runTest {
        repeat(8) { enqueueFixture("album-list2-0.json") }
        val p = provider()
        val queries = listOf(
            AlbumListQuery.AlphabeticalByName,
            AlbumListQuery.Recent,
            AlbumListQuery.Frequent,
            AlbumListQuery.Newest,
            AlbumListQuery.Random,
            AlbumListQuery.Starred,
            AlbumListQuery.ByYear(fromYear = 1990, toYear = 1999),
            AlbumListQuery.ByGenre("Synth Pop & Wave")
        )
        queries.forEach { success(p.albumList(credentials, it, 12, 24)) }
        val expected = listOf(
            "alphabeticalByName",
            "recent",
            "frequent",
            "newest",
            "random",
            "starred",
            "byYear",
            "byGenre"
        )
        expected.forEach { type ->
            val url = server.takeRequest().url
            assertEquals("/rest/getAlbumList2.view", url.encodedPath)
            assertEquals(type, url.queryParameter("type"))
            assertEquals("12", url.queryParameter("size"))
            assertEquals("24", url.queryParameter("offset"))
            if (type == "byYear") {
                assertEquals("1990", url.queryParameter("fromYear"))
                assertEquals("1999", url.queryParameter("toYear"))
                assertNull(url.queryParameter("genre"))
            } else if (type == "byGenre") {
                assertEquals("Synth Pop & Wave", url.queryParameter("genre"))
                assertTrue(url.encodedQuery.orEmpty().contains("genre=Synth%20Pop%20%26%20Wave"))
                assertNull(url.queryParameter("fromYear"))
            } else {
                assertNull(url.queryParameter("genre"))
                assertNull(url.queryParameter("fromYear"))
                assertNull(url.queryParameter("toYear"))
            }
        }
    }

    @Test
    fun `a descending year range is sent as given`() = runTest {
        enqueueFixture("album-list2-0.json")
        provider().albumList(credentials, AlbumListQuery.ByYear(fromYear = 1999, toYear = 1990), 5, 0)
        val url = server.takeRequest().url
        assertEquals("1999", url.queryParameter("fromYear"))
        assertEquals("1990", url.queryParameter("toYear"))
    }

    @Test
    fun `artist with albums decodes, with absent fields tolerated`() = runTest {
        enqueueJson(
            ok(
                """"artist":{"id":"ar-9","name":"Aster Vale","albumCount":2,"starred":"2026-03-01T10:00:00Z",""" +
                    """"album":[{"id":"al-1","name":"First"},{"id":"al-2","name":"Second","year":2001}]}"""
            )
        )
        enqueueJson(ok(""""artist":{"id":"ar-8","name":"Bare"}"""))
        val p = provider()
        val artist = success(p.artist(credentials, "ar-9"))
        val url = server.takeRequest().url
        assertEquals("/rest/getArtist.view", url.encodedPath)
        assertEquals("ar-9", url.queryParameter("id"))
        assertEquals("Aster Vale", artist.name)
        assertEquals("2026-03-01T10:00:00Z", artist.starred)
        assertEquals(listOf("al-1", "al-2"), artist.album.map { it.id })
        val bare = success(p.artist(credentials, "ar-8"))
        assertTrue(bare.album.isEmpty())
        assertEquals(0, bare.albumCount)
    }

    @Test
    fun `an artist answer without the artist is an unsupported server`() = runTest {
        enqueueJson(ok(""""other":1"""))
        assertEquals(DomainError.UnsupportedServer, failure(provider().artist(credentials, "ar-9")))
    }

    @Test
    fun `artists flattens the index and ignores the ignored articles`() = runTest {
        enqueueJson(
            ok(
                """"artists":{"ignoredArticles":"The El","lastModified":42,"index":[""" +
                    """{"name":"A","artist":[{"id":"ar-1","name":"Aster Vale","albumCount":2},""" +
                    """{"id":"ar-2","name":"Ashen"}]},""" +
                    """{"name":"B"},""" +
                    """{"name":"C","artist":[{"id":"ar-3","name":"Cinder","starred":"2026-01-01T00:00:00Z"}]}]}"""
            )
        )
        enqueueJson(ok(""""artists":{}"""))
        enqueueJson(ok(""""ignored":1"""))
        val p = provider()
        val artists = success(p.artists(credentials))
        assertEquals("/rest/getArtists.view", server.takeRequest().url.encodedPath)
        assertEquals(listOf("ar-1", "ar-2", "ar-3"), artists.map { it.id })
        assertEquals(2, artists[0].albumCount)
        assertEquals("2026-01-01T00:00:00Z", artists[2].starred)
        assertTrue(success(p.artists(credentials)).isEmpty())
        assertTrue(success(p.artists(credentials)).isEmpty())
    }

    @Test
    fun `genres decode with their counters, absent ones being zero`() = runTest {
        enqueueJson(
            ok(
                """"genres":{"genre":[{"value":"Synth Pop","songCount":12,"albumCount":3},""" +
                    """{"value":"Drone"},{"songCount":4}]}"""
            )
        )
        enqueueJson(ok(""""genres":{}"""))
        val p = provider()
        val genres = success(p.genres(credentials))
        assertEquals("/rest/getGenres.view", server.takeRequest().url.encodedPath)
        assertEquals(listOf("Synth Pop", "Drone", ""), genres.map { it.value })
        assertEquals(12, genres[0].songCount)
        assertEquals(3, genres[0].albumCount)
        assertEquals(0, genres[1].songCount)
        assertEquals(0, genres[1].albumCount)
        assertTrue(success(p.genres(credentials)).isEmpty())
    }

    @Test
    fun `songs by genre sends the encoded genre, count and offset`() = runTest {
        enqueueJson(ok(""""songsByGenre":{"song":[{"id":"tr-1","title":"One"},{"id":"tr-2","title":"Two"}]}"""))
        enqueueJson(ok(""""songsByGenre":{}"""))
        val p = provider()
        val songs = success(p.songsByGenre(credentials, "Rock/Pop é?", count = 50, offset = 100))
        val url = server.takeRequest().url
        assertEquals("/rest/getSongsByGenre.view", url.encodedPath)
        assertEquals("Rock/Pop é?", url.queryParameter("genre"))
        assertTrue(url.encodedQuery.orEmpty().contains("genre=Rock%2FPop%20%C3%A9%3F"))
        assertEquals("50", url.queryParameter("count"))
        assertEquals("100", url.queryParameter("offset"))
        assertEquals(listOf("tr-1", "tr-2"), songs.map { it.id })
        assertTrue(success(p.songsByGenre(credentials, "x", 1, 0)).isEmpty())
    }

    @Test
    fun `random songs sends the size and decodes played, play count and an absent played`() = runTest {
        enqueueJson(
            ok(
                """"randomSongs":{"song":[""" +
                    """{"id":"tr-1","title":"One","playCount":3,"played":"2026-11-20T10:00:00Z"},""" +
                    """{"id":"tr-2","title":"Two"}]}"""
            )
        )
        enqueueJson(ok(""""randomSongs":{}"""))
        enqueueJson(ok(""""randomSongs":{"song":[]}"""))
        val p = provider()
        val songs = success(p.randomSongs(credentials, 100))
        val url = server.takeRequest().url
        assertEquals("/rest/getRandomSongs.view", url.encodedPath)
        assertEquals("100", url.queryParameter("size"))
        assertEquals(listOf("tr-1", "tr-2"), songs.map { it.id })
        assertEquals(3L, songs[0].playCount)
        assertEquals("2026-11-20T10:00:00Z", songs[0].played)
        assertEquals(0L, songs[1].playCount)
        assertNull(songs[1].played)
        assertTrue(success(p.randomSongs(credentials, 100)).isEmpty())
        assertTrue(success(p.randomSongs(credentials, 100)).isEmpty())
    }

    @Test
    fun `code 70 on random songs is not found`() = runTest {
        enqueueJson(failed(70))
        assertEquals(DomainError.NotFound, failure(provider().randomSongs(credentials, 100)))
    }

    @Test
    fun `search sends the encoded query, the three counts and zero offsets`() = runTest {
        enqueueJson(
            ok(
                """"searchResult3":{"artist":[{"id":"ar-1","name":"Aster"}],""" +
                    """"album":[{"id":"al-1","name":"First"}],"song":[{"id":"tr-1","title":"One"}]}"""
            )
        )
        val result = success(provider().search(credentials, "été & \"nuit\"", 3, 4, 5))
        val url = server.takeRequest().url
        assertEquals("/rest/search3.view", url.encodedPath)
        assertEquals("été & \"nuit\"", url.queryParameter("query"))
        assertFalse(url.encodedQuery.orEmpty().contains(" "))
        assertTrue(url.encodedQuery.orEmpty().contains("%26"))
        assertEquals("3", url.queryParameter("artistCount"))
        assertEquals("4", url.queryParameter("albumCount"))
        assertEquals("5", url.queryParameter("songCount"))
        assertEquals("0", url.queryParameter("artistOffset"))
        assertEquals("0", url.queryParameter("albumOffset"))
        assertEquals("0", url.queryParameter("songOffset"))
        assertEquals(listOf("ar-1"), result.artist.map { it.id })
        assertEquals(listOf("al-1"), result.album.map { it.id })
        assertEquals(listOf("tr-1"), result.song.map { it.id })
    }

    @Test
    fun `search without a result object decodes to empty lists`() = runTest {
        enqueueJson(ok(""""searchResult3":{}"""))
        enqueueJson(ok(""""other":1"""))
        val p = provider()
        assertEquals(SearchResult3Dto(), success(p.search(credentials, "zzz", 1, 1, 1)))
        assertEquals(SearchResult3Dto(), success(p.search(credentials, "zzz", 1, 1, 1)))
    }

    @Test
    fun `star and unstar send the id parameter of their kind`() = runTest {
        repeat(6) { enqueueJson(ok(""""x":1""")) }
        val p = provider()
        success(p.star(credentials, StarKind.Song, "tr-1"))
        success(p.star(credentials, StarKind.Album, "al-1"))
        success(p.star(credentials, StarKind.Artist, "ar-1"))
        success(p.unstar(credentials, StarKind.Song, "tr-2"))
        success(p.unstar(credentials, StarKind.Album, "al-2"))
        success(p.unstar(credentials, StarKind.Artist, "ar-2"))
        val expected = listOf(
            "star" to ("id" to "tr-1"),
            "star" to ("albumId" to "al-1"),
            "star" to ("artistId" to "ar-1"),
            "unstar" to ("id" to "tr-2"),
            "unstar" to ("albumId" to "al-2"),
            "unstar" to ("artistId" to "ar-2")
        )
        expected.forEach { (endpoint, param) ->
            val url = server.takeRequest().url
            assertEquals("/rest/$endpoint.view", url.encodedPath)
            assertEquals(param.second, url.queryParameter(param.first))
            val others = listOf("id", "albumId", "artistId") - param.first
            others.forEach { assertNull(url.queryParameter(it)) }
        }
    }

    @Test
    fun `star and unstar map the subsonic error codes`() = runTest {
        listOf(40, 50, 70).forEach { enqueueJson(failed(it)) }
        listOf(40, 50, 70).forEach { enqueueJson(failed(it)) }
        val p = provider()
        assertEquals(DomainError.Unauthorized, failure(p.star(credentials, StarKind.Song, "t")))
        assertEquals(DomainError.Forbidden, failure(p.star(credentials, StarKind.Album, "a")))
        assertEquals(DomainError.NotFound, failure(p.star(credentials, StarKind.Artist, "r")))
        assertEquals(DomainError.Unauthorized, failure(p.unstar(credentials, StarKind.Song, "t")))
        assertEquals(DomainError.Forbidden, failure(p.unstar(credentials, StarKind.Album, "a")))
        assertEquals(DomainError.NotFound, failure(p.unstar(credentials, StarKind.Artist, "r")))
    }

    @Test
    fun `code 70 on artist, album and playlist is not found and 40 is unauthorized`() = runTest {
        repeat(3) { enqueueJson(failed(70)) }
        repeat(3) { enqueueJson(failed(40)) }
        val p = provider()
        assertEquals(DomainError.NotFound, failure(p.artist(credentials, "x")))
        assertEquals(DomainError.NotFound, failure(p.album(credentials, "x")))
        assertEquals(DomainError.NotFound, failure(p.playlist(credentials, "x")))
        assertEquals(DomainError.Unauthorized, failure(p.artist(credentials, "x")))
        assertEquals(DomainError.Unauthorized, failure(p.album(credentials, "x")))
        assertEquals(DomainError.Unauthorized, failure(p.playlist(credentials, "x")))
    }

    private val allCalls: List<Pair<String, suspend (OpenSubsonicProvider) -> AppResult<*>>> = listOf(
        "albumList" to { p -> p.albumList(credentials, AlbumListQuery.ByGenre("g"), 5, 0) },
        "artist" to { p -> p.artist(credentials, "ar-1") },
        "artists" to { p -> p.artists(credentials) },
        "genres" to { p -> p.genres(credentials) },
        "songsByGenre" to { p -> p.songsByGenre(credentials, "g", 5, 0) },
        "randomSongs" to { p -> p.randomSongs(credentials, 5) },
        "search" to { p -> p.search(credentials, "q", 1, 1, 1) },
        "star" to { p -> p.star(credentials, StarKind.Song, "t") },
        "unstar" to { p -> p.unstar(credentials, StarKind.Album, "a") }
    )

    @Test
    fun `no new call follows a redirect`() = runTest {
        allCalls.forEach { _ ->
            server.enqueue(
                MockResponse.Builder().code(302).addHeader("Location", server.url("/elsewhere").toString()).build()
            )
        }
        val p = provider()
        allCalls.forEach { (name, call) -> assertEquals(DomainError.RedirectNotFollowed, failure(call(p)), name) }
        assertEquals(allCalls.size, server.requestCount)
    }

    @Test
    fun `every new call maps code 40 to unauthorized`() = runTest {
        allCalls.forEach { _ -> enqueueJson(failed(40)) }
        val p = provider()
        allCalls.forEach { (name, call) -> assertEquals(DomainError.Unauthorized, failure(call(p)), name) }
    }

    @Test
    fun `every new call caps the response at 8 MiB`() = runTest {
        val filler = "x".repeat(1024)
        val big = buildString {
            append("""{"subsonic-response":{"status":"ok","version":"1.16.1","padding":[""")
            while (length < (9 shl 20)) append(""""$filler",""")
            append(""""end"]}}""")
        }
        val p = provider()
        allCalls.forEach { (name, call) ->
            enqueueJson(big)
            assertEquals(DomainError.ServerError(null), failure(call(p)), name)
        }
    }

    @Test
    fun `null values decode like absent ones`() = runTest {
        enqueueJson(ok(""""genres":{"genre":[{"value":null,"songCount":null,"albumCount":null}]}"""))
        enqueueJson(ok(""""artists":{"index":[{"name":null,"artist":null}]}"""))
        enqueueJson(ok(""""artist":{"id":"ar-1","name":null,"starred":null,"album":null}"""))
        enqueueJson(ok(""""searchResult3":{"artist":null,"album":null,"song":null}"""))
        val p = provider()
        assertEquals(GenreDto(), success(p.genres(credentials)).single())
        assertTrue(success(p.artists(credentials)).isEmpty())
        val artist = success(p.artist(credentials, "ar-1"))
        assertEquals("", artist.name)
        assertNull(artist.starred)
        assertTrue(artist.album.isEmpty())
        assertEquals(SearchResult3Dto(), success(p.search(credentials, "q", 1, 1, 1)))
    }

    @Test
    fun `search and genre calls leave their text out of the debug log`() = runTest {
        enqueueJson(ok(""""searchResult3":{}"""))
        enqueueJson(ok(""""songsByGenre":{}"""))
        val p = provider()
        p.search(credentials, "quiet night", 1, 1, 1)
        p.songsByGenre(credentials, "Dream Pop", 5, 0)
        val text = logger.entries.joinToString("\n") { it.message }
        assertTrue(text.contains("search3.view"))
        assertTrue(text.contains("getSongsByGenre.view"))
        listOf("quiet", "night", "Dream", "Pop", "sesame", "alice").forEach { assertFalse(text.contains(it), it) }
    }
}
