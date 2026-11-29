package party.maigo.music

import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl
import okio.Buffer
import okio.ByteString.Companion.toByteString

/**
 * A fake OpenSubsonic server on a local `MockWebServer`, with invented names only (see [FakeCatalog]). It serves
 * `ping`, `getAlbumList2` (every type, `size` / `offset`), `getAlbum`, `getArtist`, `getArtists`, `getPlaylists`,
 * `getPlaylist`, `getGenres`, `getSongsByGenre`, `search3` (filtered on the query), `getRandomSongs` (with
 * `playCount` and `played`), `getStarred2`, `star` / `unstar` (the state is kept and `getStarred2` reflects it) and
 * `getCoverArt` (a small PNG). Any other path is an HTTP 404. `getRandomSongs` answers a fixed shuffled order (the
 * played songs are not first), honours `size`, `genre`, `fromYear` and `toYear`.
 *
 * The test sets, while the app runs: [down] (the connection is cut before any answer, like a stopped server),
 * [pingError] and [homeError] (a Subsonic error code answered instead of the ping or of the home calls),
 * [errorFor] (a Subsonic error code, 40, 50 or 70, for one path such as `/rest/getAlbum.view`), [emptyLibrary] (a
 * server with no music), [serverType] and [freshAccount]
 * (no play, no favorite, nothing played lately; the stars kept come back when it is off). [callsTo] counts the
 * calls of an endpoint and [calls] keeps their parameters (never the credentials), the calls received while [down]
 * included.
 */
@Suppress("TooManyFunctions", "CyclomaticComplexMethod", "ReturnCount") // a test double: one function per call
class FakeOpenSubsonicServer {
    private val server = MockWebServer()
    private val catalog = FakeCatalog()
    private val counts = ConcurrentHashMap<String, AtomicInteger>()
    private val journal = CopyOnWriteArrayList<RecordedCall>()

    @Volatile
    var down = false

    @Volatile
    var pingError: Int? = null

    @Volatile
    var homeError: Int? = null

    /** A Subsonic error code answered for one path (`/rest/<endpoint>.view`), whatever the other settings. */
    val errorFor: MutableMap<String, Int> = ConcurrentHashMap()

    /** A new account: no play, no favorite, nothing played lately. */
    var freshAccount: Boolean
        get() = catalog.fresh
        set(value) {
            catalog.fresh = value
        }

    /** The server type every answer announces (`navidrome`, `airsonic`...): the settings show a mark for it. */
    @Volatile
    var serverType = "navidrome"

    /** A server that holds no music: every list answers empty (albums, artists, playlists, genres, songs, search). */
    @Volatile
    var emptyLibrary = false

    /** Stars a song or an album as if the user had, with no call recorded. */
    fun starSong(id: String) = check(catalog.star(FakeCatalog.Kind.Song, id, on = true)) { "unknown song" }

    fun starAlbum(id: String) = check(catalog.star(FakeCatalog.Kind.Album, id, on = true)) { "unknown album" }

    fun isSongStarred(id: String) = catalog.isStarred(FakeCatalog.Kind.Song, id)

    fun isAlbumStarred(id: String) = catalog.isStarred(FakeCatalog.Kind.Album, id)

    val port: Int get() = server.port

    val baseUrl: String get() = "http://localhost:${server.port}"

    /** Number of pings received. */
    val pings: Int get() = callsTo("ping")

    /** One call received: its path and its query parameters, without the credentials. */
    data class RecordedCall(val path: String, val params: Map<String, List<String>>) {
        val id: String? get() = params["id"]?.firstOrNull()
        val albumId: String? get() = params["albumId"]?.firstOrNull()
        val artistId: String? get() = params["artistId"]?.firstOrNull()
    }

    /** Number of calls to [endpoint] (`getAlbum`, not the path). */
    fun callsTo(endpoint: String): Int = counts[pathOf(endpoint)]?.get() ?: 0

    /** The calls to [endpoint], in the order received. */
    fun calls(endpoint: String): List<RecordedCall> = journal.filter { it.path == pathOf(endpoint) }

    fun resetCalls() {
        counts.clear()
        journal.clear()
    }

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                record(request.url)
                if (down) return MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
                return answer(request.url)
            }
        }
        server.start()
    }

    fun close() {
        server.close()
    }

    /** The oldest request not yet taken, or null after the timeout. */
    fun takeRequest(timeout: Long, unit: TimeUnit): RecordedRequest? = server.takeRequest(timeout, unit)

    private fun record(url: HttpUrl) {
        val path = url.encodedPath
        counts.getOrPut(path) { AtomicInteger() }.incrementAndGet()
        journal.add(RecordedCall(path, queryOf(url)))
    }

    private fun answer(url: HttpUrl): MockResponse {
        val path = url.encodedPath
        errorFor[path]?.let { return json(failure(it)) }
        if (path == PING) return json(pingError?.let(::failure) ?: ok())
        if (path in HOME_PATHS) homeError?.let { return json(failure(it)) }
        if (path == COVER_ART) return image()
        val body = bodyFor(path, url) ?: return MockResponse.Builder().code(HTTP_NOT_FOUND).build()
        return json(body)
    }

    private fun bodyFor(path: String, url: HttpUrl): String? {
        if (emptyLibrary) emptyBodyFor(path)?.let { return it }
        return catalogBodyFor(path, url)
    }

    private fun emptyBodyFor(path: String): String? {
        val nothing = buildJsonObject {}
        return when (path) {
            "/rest/getAlbumList2.view" -> ok("albumList2" to nothing)
            "/rest/getArtists.view" -> ok(
                "artists" to buildJsonObject {
                    put("ignoredArticles", "")
                    put("index", JsonArray(emptyList()))
                }
            )
            "/rest/getPlaylists.view" -> ok("playlists" to nothing)
            "/rest/getGenres.view" -> ok("genres" to nothing)
            "/rest/search3.view" -> ok("searchResult3" to nothing)
            "/rest/getRandomSongs.view" -> ok("randomSongs" to nothing)
            "/rest/getSongsByGenre.view" -> ok("songsByGenre" to nothing)
            "/rest/getStarred2.view" -> ok("starred2" to nothing)
            else -> null
        }
    }

    private fun catalogBodyFor(path: String, url: HttpUrl): String? = when (path) {
        "/rest/getAlbumList2.view" -> albumList(url)
        "/rest/getAlbum.view" -> catalog.album(url.id())?.let { ok("album" to catalog.albumJson(it, withSongs = true)) }
            ?: failure(CODE_NOT_FOUND)
        "/rest/getArtist.view" -> artist(url)
        "/rest/getArtists.view" -> ok("artists" to artistsIndex())
        "/rest/getPlaylists.view" -> ok(
            "playlists" to buildJsonObject {
                put("playlist", JsonArray(catalog.playlists.map { catalog.playlistJson(it) }))
            }
        )
        "/rest/getPlaylist.view" -> catalog.playlist(url.id())?.let {
            ok("playlist" to catalog.playlistJson(it, withEntries = true))
        } ?: failure(CODE_NOT_FOUND)
        "/rest/getGenres.view" -> genres()
        "/rest/getSongsByGenre.view" -> songsByGenre(url)
        "/rest/search3.view" -> search(url)
        "/rest/getRandomSongs.view" -> randomSongs(url)
        "/rest/getStarred2.view" -> ok("starred2" to catalog.starredJson())
        "/rest/star.view" -> star(url, on = true)
        "/rest/unstar.view" -> star(url, on = false)
        else -> null
    }

    private fun albumList(url: HttpUrl): String {
        val type = url.queryParameter("type") ?: return failure(CODE_MISSING_PARAMETER)
        val albums = catalog.albumList(
            type,
            url.queryParameter("genre"),
            url.queryParameter("fromYear")?.toIntOrNull(),
            url.queryParameter("toYear")?.toIntOrNull()
        ) ?: return failure(CODE_GENERIC)
        val offset = url.intParam("offset", 0)
        val size = url.intParam("size", DEFAULT_PAGE).coerceAtMost(MAX_PAGE)
        val page = albums.drop(offset).take(size)
        return ok("albumList2" to buildJsonObject { put("album", JsonArray(page.map { catalog.albumJson(it) })) })
    }

    private fun artist(url: HttpUrl): String {
        val artist = catalog.artist(url.id()) ?: return failure(CODE_NOT_FOUND)
        val albums = catalog.albumsOf(artist.id)
        val json = JsonObject(
            catalog.artistJson(artist) + ("album" to JsonArray(albums.map { catalog.albumJson(it) }))
        )
        return ok("artist" to json)
    }

    private fun artistsIndex(): JsonObject = buildJsonObject {
        put("ignoredArticles", "")
        val letters = catalog.artists.sortedBy { it.name }.groupBy { it.name.first().uppercaseChar().toString() }
        put(
            "index",
            JsonArray(
                letters.map { (letter, artists) ->
                    buildJsonObject {
                        put("name", letter)
                        put("artist", JsonArray(artists.map(catalog::artistJson)))
                    }
                }
            )
        )
    }

    private fun genres(): String {
        val genres = catalog.genres().map { genre ->
            buildJsonObject {
                put("value", genre)
                put("songCount", catalog.songsOfGenre(genre).size)
                put("albumCount", catalog.albums.count { it.genre == genre })
            }
        }
        return ok("genres" to buildJsonObject { put("genre", JsonArray(genres)) })
    }

    private fun songsByGenre(url: HttpUrl): String {
        val songs = catalog.songsOfGenre(url.queryParameter("genre").orEmpty())
            .drop(url.intParam("offset", 0)).take(url.intParam("count", DEFAULT_PAGE))
        return ok("songsByGenre" to buildJsonObject { put("song", JsonArray(songs.map(catalog::songJson))) })
    }

    private fun search(url: HttpUrl): String {
        val query = url.queryParameter("query").orEmpty().trim().trim('"', '*').lowercase()
        fun <T> found(items: List<T>, name: (T) -> String, kind: String, defaultCount: Int = DEFAULT_SEARCH): List<T> =
            items.filter { name(it).lowercase().contains(query) }
                .drop(url.intParam("${kind}Offset", 0)).take(url.intParam("${kind}Count", defaultCount))
        val artists = found(catalog.artists, { it.name }, "artist")
        val albums = found(catalog.albums, { it.name }, "album")
        val songs = found(catalog.songs, { it.title }, "song")
        val result = buildJsonObject {
            if (artists.isNotEmpty()) put("artist", JsonArray(artists.map(catalog::artistJson)))
            if (albums.isNotEmpty()) put("album", JsonArray(albums.map { catalog.albumJson(it) }))
            if (songs.isNotEmpty()) put("song", JsonArray(songs.map(catalog::songJson)))
        }
        return ok("searchResult3" to result)
    }

    private fun randomSongs(url: HttpUrl): String {
        val genre = url.queryParameter("genre")
        val years = (url.intParam("fromYear", Int.MIN_VALUE))..(url.intParam("toYear", Int.MAX_VALUE))
        val byYear = url.queryParameter("fromYear") != null || url.queryParameter("toYear") != null
        val songs = catalog.randomOrder
            .filter { song ->
                val album = catalog.album(song.albumId)
                (genre == null || album?.genre == genre) && (!byYear || album?.year in years)
            }
            .take(url.intParam("size", DEFAULT_RANDOM).coerceAtMost(MAX_PAGE))
        return ok("randomSongs" to buildJsonObject { put("song", JsonArray(songs.map(catalog::songJson))) })
    }

    private fun star(url: HttpUrl, on: Boolean): String {
        val targets = url.queryParameterValues("id").filterNotNull().map { FakeCatalog.Kind.Song to it } +
            url.queryParameterValues("albumId").filterNotNull().map { FakeCatalog.Kind.Album to it } +
            url.queryParameterValues("artistId").filterNotNull().map { FakeCatalog.Kind.Artist to it }
        if (targets.isEmpty()) return failure(CODE_MISSING_PARAMETER)
        val unknown = targets.any { (kind, id) -> !catalog.star(kind, id, on) }
        return if (unknown) failure(CODE_NOT_FOUND) else ok()
    }

    private fun ok(vararg parts: Pair<String, JsonElement>): String = JsonObject(
        mapOf(
            "subsonic-response" to JsonObject(
                buildMap {
                    put("status", JsonPrimitive("ok"))
                    put("version", JsonPrimitive("1.16.1"))
                    put("type", JsonPrimitive(serverType))
                    put("serverVersion", JsonPrimitive("0.54.0"))
                    put("openSubsonic", JsonPrimitive(true))
                    putAll(parts)
                }
            )
        )
    ).toString()

    private fun failure(code: Int) =
        """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":$code,"message":"Failed"}}}"""

    private fun json(body: String) = MockResponse.Builder()
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private fun image() = MockResponse.Builder()
        .addHeader("Content-Type", "image/png")
        .body(Buffer().write(PNG))
        .build()

    private fun queryOf(url: HttpUrl): Map<String, List<String>> = url.queryParameterNames
        .filterNot { it in CREDENTIAL_PARAMETERS }
        .associateWith { name -> url.queryParameterValues(name).filterNotNull() }

    private fun HttpUrl.id() = queryParameter("id").orEmpty()

    private fun HttpUrl.intParam(name: String, default: Int) = queryParameter(name)?.toIntOrNull() ?: default

    private fun pathOf(endpoint: String) = "/rest/$endpoint.view"

    companion object {
        const val PING = "/rest/ping.view"
        const val HTTP_NOT_FOUND = 404
        const val USERNAME = "alice"
        const val PASSWORD = "secret"

        /** Tag of a quick pick tile of the home: the id of the invented track, played once, behind the prefix. */
        const val TRACK_TILE_TAG = "tile-track-tr-1"

        private const val COVER_ART = "/rest/getCoverArt.view"
        private const val CODE_GENERIC = 0
        private const val CODE_MISSING_PARAMETER = 10
        private const val CODE_NOT_FOUND = 70
        private const val DEFAULT_PAGE = 10
        private const val DEFAULT_RANDOM = 10
        private const val DEFAULT_SEARCH = 20
        private const val MAX_PAGE = 500

        /** The calls that `homeError` answers with an error. */
        private val HOME_PATHS = setOf(
            "/rest/getAlbumList2.view",
            "/rest/getStarred2.view",
            "/rest/getRandomSongs.view",
            "/rest/getGenres.view",
            "/rest/search3.view"
        )

        private val CREDENTIAL_PARAMETERS = setOf("u", "p", "t", "s", "c", "v", "f")

        /** A 1x1 PNG. */
        private val PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="
        ).toByteString()
    }
}
