package party.maigo.music

import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect

/**
 * A fake OpenSubsonic server on a local `MockWebServer`, with invented names only. It answers the ping and the
 * home calls (`getAlbumList2`, `getStarred2`, `getRandomSongs`, `getGenres` and an empty `search3` for the artists
 * row); any other path, covers included, is an HTTP 404. The
 * test flips [down] (the connection is cut before any answer, like a stopped server) and sets [pingError] and
 * [homeError] (a Subsonic error code answered instead of the ping or of the home calls) while the app runs.
 */
class FakeOpenSubsonicServer {
    private val server = MockWebServer()
    private val pingCalls = AtomicInteger()

    @Volatile
    var down = false

    @Volatile
    var pingError: Int? = null

    @Volatile
    var homeError: Int? = null

    val port: Int get() = server.port

    val baseUrl: String get() = "http://localhost:${server.port}"

    /** Number of pings received. */
    val pings: Int get() = pingCalls.get()

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (down) return MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
                val path = request.url.encodedPath
                if (path == PING) pingCalls.incrementAndGet()
                val body = bodyFor(path) ?: return MockResponse.Builder().code(HTTP_NOT_FOUND).build()
                return json(body)
            }
        }
        server.start()
    }

    fun close() {
        server.close()
    }

    /** The oldest request not yet taken, or null after the timeout. */
    fun takeRequest(timeout: Long, unit: TimeUnit): RecordedRequest? = server.takeRequest(timeout, unit)

    private fun bodyFor(path: String): String? = when (path) {
        PING -> pingError?.let(::failure) ?: OK_PING
        "/rest/getAlbumList2.view" -> homeError?.let(::failure) ?: ALBUM_LIST
        "/rest/getStarred2.view" -> homeError?.let(::failure) ?: STARRED_EMPTY
        "/rest/getRandomSongs.view" -> homeError?.let(::failure) ?: RANDOM_SONGS
        "/rest/getGenres.view" -> homeError?.let(::failure) ?: GENRES
        "/rest/search3.view" -> homeError?.let(::failure) ?: SEARCH_EMPTY
        else -> null
    }

    private fun failure(code: Int) =
        """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":$code,"message":"Failed"}}}"""

    private fun json(body: String) = MockResponse.Builder()
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    companion object {
        const val PING = "/rest/ping.view"
        const val HTTP_NOT_FOUND = 404
        const val USERNAME = "alice"
        const val PASSWORD = "secret"

        /** Tag of a quick pick tile of the home: the id of the invented track, played once, behind the prefix. */
        const val TRACK_TILE_TAG = "tile-track-tr-1"

        private const val HEADER = """"status":"ok","version":"1.16.1","type":"navidrome","serverVersion":"0.54.0","""
        private const val OK_PING = """{"subsonic-response":{$HEADER"openSubsonic":true}}"""
        private const val ALBUM_LIST = """{"subsonic-response":{$HEADER"openSubsonic":true,"albumList2":{"album":[""" +
            """{"id":"al-1","name":"First Light","artist":"Aster Vale","artistId":"ar-1","songCount":3,""" +
            """"duration":612,"year":2024,"created":"2026-01-02T03:04:05Z","displayArtist":"Aster Vale"},""" +
            """{"id":"al-2","name":"Second Wind","artist":"Aster Vale","artistId":"ar-1","songCount":1,""" +
            """"duration":200,"created":"2026-01-02T03:04:06Z","displayArtist":"Aster Vale"}""" +
            """]}}}"""
        private const val STARRED_EMPTY = """{"subsonic-response":{$HEADER"openSubsonic":true,"starred2":{}}}"""
        private const val RANDOM_SONGS = """{"subsonic-response":{$HEADER"openSubsonic":true,""" +
            """"randomSongs":{"song":[""" +
            """{"id":"tr-1","albumId":"al-1","title":"Open Window","artist":"Aster Vale","artistId":"ar-1",""" +
            """"displayArtist":"Aster Vale","duration":201,"playCount":3,"played":"2026-02-03T04:05:06Z"},""" +
            """{"id":"tr-2","albumId":"al-1","title":"Slow Tide","artist":"Aster Vale","artistId":"ar-1",""" +
            """"displayArtist":"Aster Vale","duration":187},""" +
            """{"id":"tr-3","albumId":"al-2","title":"Paper Boats","artist":"Aster Vale","artistId":"ar-1",""" +
            """"displayArtist":"Aster Vale","duration":200}""" +
            """]}}}"""
        private const val GENRES = """{"subsonic-response":{$HEADER"openSubsonic":true,"genres":{"genre":[""" +
            """{"value":"Dream Folk","songCount":4,"albumCount":2}""" +
            """]}}}"""
        private const val SEARCH_EMPTY = """{"subsonic-response":{$HEADER"openSubsonic":true,"searchResult3":{}}}"""
    }
}
