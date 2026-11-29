package party.maigo.music

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The fake server on the JVM: the same files are compiled into the instrumented journeys. */
class FakeOpenSubsonicServerTest {
    private val fake = FakeOpenSubsonicServer()
    private val client = OkHttpClient()

    @Before
    fun setUp() {
        fake.start()
    }

    @After
    fun tearDown() {
        fake.close()
    }

    private fun raw(endpoint: String, vararg params: Pair<String, String>): okhttp3.Response {
        val url = fake.baseUrl.toHttpUrl().newBuilder().addPathSegments("rest/$endpoint.view")
            .addQueryParameter("u", FakeOpenSubsonicServer.USERNAME)
            .addQueryParameter("t", "token")
        params.forEach { (key, value) -> url.addQueryParameter(key, value) }
        return client.newCall(Request.Builder().url(url.build()).build()).execute()
    }

    private fun call(endpoint: String, vararg params: Pair<String, String>): JsonObject = raw(endpoint, *params).use {
        Json.parseToJsonElement(it.body.string()).jsonObject.getValue("subsonic-response").jsonObject
    }

    private fun JsonObject.list(container: String, key: String): List<JsonObject> =
        (this[container]?.jsonObject?.get(key) as? JsonArray).orEmpty().map { it.jsonObject }

    private fun JsonObject.items(key: String): List<JsonObject> =
        (this[key] as? JsonArray).orEmpty().map { it.jsonObject }

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    private fun ids(list: List<JsonObject>) = list.map { it.text("id") }

    private fun albumList(
        type: String,
        size: Int = 500,
        offset: Int = 0,
        extra: List<Pair<String, String>> = emptyList()
    ) = call("getAlbumList2", "type" to type, "size" to "$size", "offset" to "$offset", *extra.toTypedArray())
        .list("albumList2", "album")

    private fun artistIds(albums: List<JsonObject>) = albums.map { it.text("artistId") }.toSet()

    private fun errorCode(response: JsonObject) =
        response.getValue("error").jsonObject.getValue("code").jsonPrimitive.int

    @Test
    fun theHomeCallsStillAnswerAsBefore() {
        assertEquals("ok", call("ping").text("status"))
        assertEquals(1, fake.pings)
        assertEquals(404, raw("getBookmarks").use { it.code })
        val random = call("getRandomSongs", "size" to "100").list("randomSongs", "song")
        val tile = random.first { it.text("id") == "tr-1" }
        assertTrue(tile.getValue("playCount").jsonPrimitive.int > 0)
        assertNotNull(tile.text("played"))
        assertTrue(call("getStarred2")["starred2"]?.jsonObject.orEmpty().isEmpty())
        assertTrue(call("getGenres").list("genres", "genre").isNotEmpty())
        assertEquals(
            setOf("al-1", "al-2"),
            albumList("newest").map {
                it.text("id")
            }.toSet().intersect(setOf("al-1", "al-2"))
        )
    }

    @Test
    fun theHomeErrorsAndThePingErrorStillApply() {
        fake.pingError = 40
        assertEquals(40, errorCode(call("ping")))
        fake.pingError = null
        fake.homeError = 50
        assertEquals(50, errorCode(call("getAlbumList2", "type" to "recent")))
        assertEquals(50, errorCode(call("getRandomSongs")))
        assertEquals("ok", call("getAlbum", "id" to "al-1").text("status"))
    }

    @Test
    fun theAlbumListPagesThroughTheWholeCatalog() {
        val all = albumList("newest")
        assertTrue(all.size >= 120)
        assertEquals(all.size, ids(all).toSet().size)
        val pages = (0 until all.size step 50).flatMap { albumList("newest", size = 50, offset = it) }
        assertEquals(ids(all), ids(pages))
        assertEquals(3, albumList("newest", size = 3).size)
        assertTrue(albumList("newest", offset = all.size).isEmpty())
    }

    @Test
    fun everyListTypeIsServed() {
        val recent = albumList("recent")
        val frequent = albumList("frequent")
        assertTrue(recent.isNotEmpty() && frequent.isNotEmpty())
        assertTrue(albumList("random").isNotEmpty())
        assertTrue(albumList("starred").isEmpty())
        val byName = albumList("alphabeticalByName").map { it.text("name").orEmpty().lowercase() }
        assertEquals(byName.sorted(), byName)
        assertTrue(albumList("alphabeticalByArtist").isNotEmpty())
        val years = albumList("byYear", extra = listOf("fromYear" to "2024", "toYear" to "2025")).map {
            it.getValue("year").jsonPrimitive.int
        }
        assertTrue(years.isNotEmpty() && years.all { it in 2024..2025 })
        val genre = albumList("byGenre", extra = listOf("genre" to "Dream Folk"))
        assertTrue(genre.isNotEmpty() && genre.all { it.text("genre") == "Dream Folk" })
        assertEquals(0, errorCode(call("getAlbumList2", "type" to "nonsense")))
    }

    @Test
    fun theMostPlayedAndTheNewestShareArtists() {
        val frequentArtists = artistIds(albumList("frequent"))
        val newestArtists = artistIds(albumList("newest", size = 300))
        assertTrue(frequentArtists.size >= 2)
        assertTrue(newestArtists.containsAll(frequentArtists))
        val newestOfTop = albumList("newest", size = 300).filter { it.text("artistId") in frequentArtists }
        assertTrue(newestOfTop.size > albumList("frequent").size)
    }

    @Test
    fun anAlbumHasItsDiscsAndAGuestTrackHasTwoArtists() {
        val album = call("getAlbum", "id" to "al-3").getValue("album").jsonObject
        assertEquals("Les Heures Bleues", album.text("name"))
        val songs = album.getValue("song").jsonArray.map { it.jsonObject }
        assertEquals(setOf(1, 2), songs.map { it.getValue("discNumber").jsonPrimitive.int }.toSet())
        assertEquals(album.getValue("songCount").jsonPrimitive.int, songs.size)
        val duo = call("getAlbum", "id" to "al-4").getValue("album").jsonObject.getValue("song").jsonArray
            .map { it.jsonObject }.first { it.getValue("artists").jsonArray.size == 2 }
        assertEquals(2, duo.getValue("artists").jsonArray.size)
    }

    @Test
    fun anUnknownIdIsNotFound() {
        assertEquals(70, errorCode(call("getAlbum", "id" to "nope")))
        assertEquals(70, errorCode(call("getArtist", "id" to "nope")))
        assertEquals(70, errorCode(call("getPlaylist", "id" to "nope")))
    }

    @Test
    fun theArtistsComeWithAnArtistWithoutImage() {
        val artists = call("getArtists").getValue("artists").jsonObject.getValue("index").jsonArray
            .flatMap { it.jsonObject.getValue("artist").jsonArray }.map { it.jsonObject }
        assertTrue(artists.any { it.text("name") == "Mira Vale" })
        assertTrue(artists.any { it["coverArt"] == null })
        assertTrue(artists.any { it["coverArt"] != null })
        val mira = call("getArtist", "id" to "ar-2").getValue("artist").jsonObject
        val albums = mira.getValue("album").jsonArray.map { it.jsonObject }
        assertEquals(mira.getValue("albumCount").jsonPrimitive.int, albums.size)
        assertTrue(albums.any { it.text("name") == "Les Heures Bleues" })
    }

    @Test
    fun theSearchFiltersOnTheQuery() {
        val result = call(
            "search3",
            "query" to "heures",
            "artistCount" to "20",
            "albumCount" to "20",
            "songCount" to "20"
        )
        assertEquals(listOf("Les Heures Bleues"), result.list("searchResult3", "album").map { it.text("name") })
        assertTrue(result.list("searchResult3", "artist").isEmpty())
        val artist = call("search3", "query" to "mira", "artistCount" to "20", "albumCount" to "0", "songCount" to "0")
        assertEquals(listOf("Mira Vale"), artist.list("searchResult3", "artist").map { it.text("name") })
        assertTrue(artist.list("searchResult3", "album").isEmpty())
        val none = call("search3", "query" to "zzzz", "artistCount" to "20", "albumCount" to "20", "songCount" to "20")
        assertTrue(none["searchResult3"]?.jsonObject.orEmpty().isEmpty())
        val songs = call(
            "search3",
            "query" to "",
            "songCount" to "5",
            "songOffset" to "2",
            "artistCount" to "0",
            "albumCount" to "0"
        )
        assertEquals(5, songs.list("searchResult3", "song").size)
    }

    @Test
    fun theGenresAndTheirSongsAreServed() {
        val genres = call("getGenres").list("genres", "genre")
        val dream = genres.first { it.text("value") == "Dream Folk" }
        val songs = call("getSongsByGenre", "genre" to "Dream Folk", "count" to "500").list("songsByGenre", "song")
        assertEquals(dream.getValue("songCount").jsonPrimitive.int, songs.size)
        assertEquals(
            2,
            call(
                "getSongsByGenre",
                "genre" to "Dream Folk",
                "count" to "2",
                "offset" to "1"
            ).list("songsByGenre", "song").size
        )
    }

    @Test
    fun theTwoPlaylistsAreServed() {
        val playlists = call("getPlaylists").list("playlists", "playlist")
        assertEquals(2, playlists.size)
        val first = call("getPlaylist", "id" to playlists.first().text("id").orEmpty()).getValue("playlist").jsonObject
        assertEquals(first.getValue("songCount").jsonPrimitive.int, first.getValue("entry").jsonArray.size)
    }

    @Test
    fun theRandomSongsCarryTheirPlays() {
        val songs = call("getRandomSongs", "size" to "100").list("randomSongs", "song")
        assertEquals(100, songs.size)
        assertEquals(10, call("getRandomSongs").list("randomSongs", "song").size)
        val played = songs.filter { it["playCount"] != null }
        assertTrue(played.size >= 3 && played.size < songs.size)
        assertTrue(played.all { it["played"] != null })
        assertTrue(songs.any { it["played"] == null })
        assertTrue(songs.take(2).all { it["played"] == null })
    }

    @Test
    fun aNewAccountHasNoPlayNoFavoriteNoRecent() {
        fake.freshAccount = true
        val songs = call("getRandomSongs", "size" to "100").list("randomSongs", "song")
        assertTrue(songs.isNotEmpty())
        assertTrue(songs.all { it["playCount"] == null && it["played"] == null })
        assertTrue(albumList("recent").isEmpty())
        assertTrue(albumList("frequent").isEmpty())
        assertTrue(albumList("newest").isNotEmpty())
        assertTrue(call("getStarred2")["starred2"]?.jsonObject.orEmpty().isEmpty())
    }

    @Test
    fun anEmptyLibraryAnswersEveryListEmptyAndComesBack() {
        fake.emptyLibrary = true
        assertTrue(albumList("newest").isEmpty())
        assertTrue(albumList("alphabeticalByName").isEmpty())
        assertTrue(call("getArtists").getValue("artists").jsonObject.items("index").isEmpty())
        assertTrue(call("getPlaylists").list("playlists", "playlist").isEmpty())
        assertTrue(call("getGenres").list("genres", "genre").isEmpty())
        assertTrue(call("getSongsByGenre", "genre" to "Ambient").list("songsByGenre", "song").isEmpty())
        assertTrue(call("getRandomSongs", "size" to "50").list("randomSongs", "song").isEmpty())
        assertTrue(call("getStarred2")["starred2"]?.jsonObject.orEmpty().isEmpty())
        val found = call("search3", "query" to "a")["searchResult3"]?.jsonObject.orEmpty()
        assertTrue(found.isEmpty())
        assertEquals("ok", call("ping").text("status"))
        fake.emptyLibrary = false
        assertTrue(albumList("newest").isNotEmpty())
    }

    @Test
    fun aNewAccountHidesTheStarsAndShowsThemBackAfterwards() {
        call("star", "id" to "tr-1")
        call("star", "albumId" to "al-3")
        fake.freshAccount = true
        assertTrue(call("getStarred2")["starred2"]?.jsonObject.orEmpty().isEmpty())
        assertTrue(albumList("starred").isEmpty())
        assertNull(call("getAlbum", "id" to "al-3").getValue("album").jsonObject["starred"])
        fake.freshAccount = false
        assertEquals(listOf("tr-1"), ids(call("getStarred2").getValue("starred2").jsonObject.items("song")))
    }

    @Test
    fun theRandomSongsComeShuffledWithTheSameOrderEveryTime() {
        val first = ids(call("getRandomSongs", "size" to "100").list("randomSongs", "song"))
        assertEquals(first, ids(call("getRandomSongs", "size" to "100").list("randomSongs", "song")))
        assertEquals(first.take(5), ids(call("getRandomSongs", "size" to "5").list("randomSongs", "song")))
        assertTrue(first.containsAll(listOf("tr-1", "tr-4", "tr-6", "tr-8")))
        assertTrue(first.indexOf("tr-4") > first.indexOf("tr-6"))
        val genre = call("getRandomSongs", "size" to "500", "genre" to "Ambient").list("randomSongs", "song")
        assertTrue(genre.isNotEmpty() && genre.all { it.text("genre") == "Ambient" })
        val years = call("getRandomSongs", "size" to "500", "fromYear" to "2024", "toYear" to "2025")
            .list("randomSongs", "song")
        assertTrue(years.isNotEmpty() && years.all { it.getValue("year").jsonPrimitive.int in 2024..2025 })
    }

    @Test
    fun theStarredStateIsKeptAndReflected() {
        call("star", "id" to "tr-1")
        call("star", "albumId" to "al-3")
        call("star", "artistId" to "ar-2")
        val starred = call("getStarred2").getValue("starred2").jsonObject
        assertEquals(listOf("tr-1"), ids(starred.items("song")))
        assertEquals(listOf("al-3"), ids(starred.items("album")))
        assertEquals(listOf("ar-2"), ids(starred.items("artist")))
        assertNotNull(call("getAlbum", "id" to "al-3").getValue("album").jsonObject["starred"])
        assertEquals(listOf("al-3"), ids(albumList("starred")))
        call("unstar", "id" to "tr-1")
        call("unstar", "albumId" to "al-3")
        call("unstar", "artistId" to "ar-2")
        assertTrue(call("getStarred2")["starred2"]?.jsonObject.orEmpty().isEmpty())
        assertEquals(70, errorCode(call("star", "id" to "nope")))
    }

    @Test
    fun theCoverIsASmallImage() {
        raw("getCoverArt", "id" to "al-1", "size" to "96").use {
            assertEquals("image/png", it.header("Content-Type"))
            val bytes = it.body.bytes()
            assertTrue(bytes.size in 8..2_000)
            assertEquals(0x89, bytes[0].toInt() and 0xFF)
            assertEquals('P'.code, bytes[1].toInt())
        }
    }

    @Test
    fun aCodeSetForOnePathAnswersThereOnly() {
        listOf(40, 50, 70).forEach { code ->
            fake.errorFor["/rest/getAlbum.view"] = code
            assertEquals(code, errorCode(call("getAlbum", "id" to "al-1")))
            assertEquals("ok", call("getArtist", "id" to "ar-1").text("status"))
        }
        fake.errorFor.remove("/rest/getAlbum.view")
        assertEquals("ok", call("getAlbum", "id" to "al-1").text("status"))
        fake.errorFor["/rest/getCoverArt.view"] = 70
        assertEquals(70, errorCode(call("getCoverArt", "id" to "al-1")))
    }

    @Test
    fun theCallsAreCountedAndTheirIdsKept() {
        call("getAlbum", "id" to "al-1")
        call("getAlbum", "id" to "al-2")
        call("star", "albumId" to "al-1")
        call("star", "artistId" to "ar-1")
        assertEquals(2, fake.callsTo("getAlbum"))
        assertEquals(0, fake.callsTo("getArtist"))
        assertEquals(listOf("al-1", "al-2"), fake.calls("getAlbum").map { it.id })
        assertEquals(listOf("al-1"), fake.calls("star").mapNotNull { it.albumId })
        assertEquals(listOf("ar-1"), fake.calls("star").mapNotNull { it.artistId })
        assertTrue(fake.calls("getAlbum").none { it.params.containsKey("t") || it.params.containsKey("u") })
        fake.resetCalls()
        assertEquals(0, fake.callsTo("getAlbum"))
    }

    @Test
    fun aServerThatIsDownCutsTheConnection() {
        fake.down = true
        try {
            call("ping")
            fail("The connection should have been cut")
        } catch (_: IOException) {
            assertTrue(fake.down)
        }
        assertEquals(1, fake.callsTo("ping"))
        fake.down = false
        assertEquals("ok", call("ping").text("status"))
    }

    @Test
    fun theServerTypeIsSetByTheTestAndAnsweredByEveryCall() {
        assertEquals("navidrome", call("ping").text("type"))
        fake.serverType = "airsonic"
        assertEquals("airsonic", call("ping").text("type"))
        assertEquals("airsonic", call("getStarred2").text("type"))
    }

    @Test
    fun aTestSeedsAndReadsTheStarsWithoutACall() {
        fake.starSong("tr-4")
        fake.starAlbum("al-3")
        assertTrue(fake.isSongStarred("tr-4"))
        assertTrue(fake.isAlbumStarred("al-3"))
        assertEquals(listOf("tr-4"), ids(call("getStarred2").getValue("starred2").jsonObject.items("song")))
        assertEquals(0, fake.callsTo("star"))
        call("unstar", "id" to "tr-4")
        assertTrue(!fake.isSongStarred("tr-4"))
        assertTrue(!fake.isAlbumStarred("al-1"))
    }
}
