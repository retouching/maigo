package party.maigo.music

import java.time.Instant
import kotlin.random.Random
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal data class FakeArtist(val id: String, val name: String, val hasImage: Boolean = true)

internal data class FakeSong(
    val id: String,
    val albumId: String,
    val title: String,
    val artistIds: List<String>,
    val track: Int,
    val disc: Int,
    val duration: Int,
    val playCount: Long = 0,
    val played: String? = null
)

internal data class FakeAlbum(
    val id: String,
    val name: String,
    val artistIds: List<String>,
    val year: Int?,
    val genre: String,
    val created: String,
    val songs: List<FakeSong>
)

/** Builds the songs of one album: the album id and, unless given, its artists. */
internal class SongScope(private val albumId: String, private val albumArtistIds: List<String>) {
    @Suppress("LongParameterList")
    fun song(
        id: String,
        title: String,
        track: Int,
        disc: Int,
        duration: Int,
        artistIds: List<String> = albumArtistIds,
        playCount: Long = 0,
        played: String? = null
    ) = FakeSong(id, albumId, title, artistIds, track, disc, duration, playCount, played)
}

internal data class FakePlaylist(val id: String, val name: String, val songIds: List<String>)

/**
 * The invented catalog of [FakeOpenSubsonicServer]: five artists (one without image), a few hand-made albums (one
 * with two discs, one with a guest track on two artists), 120 generated albums for the pagination, two playlists,
 * and the favorites the app stars and unstars. Names are invented; nothing comes from a real library.
 */
@Suppress("TooManyFunctions") // a test double: the data and the JSON of every call
internal class FakeCatalog {
    val artists = listOf(
        FakeArtist("ar-1", "Aster Vale"),
        FakeArtist("ar-2", "Mira Vale"),
        FakeArtist("ar-3", "Nova Reyes"),
        FakeArtist("ar-4", "Sans Visage", hasImage = false)
    )

    private val handMade = listOf(
        buildAlbum("al-1", "First Light", listOf("ar-1"), 2024, DREAM_FOLK, "2026-01-02T03:04:05Z") {
            listOf(
                song("tr-1", "Open Window", 1, 1, 201, playCount = 3, played = "2026-02-03T04:05:06Z"),
                song("tr-2", "Slow Tide", 2, 1, 187),
                song("tr-9", "Late Lantern", 3, 1, 224)
            )
        },
        buildAlbum("al-2", "Second Wind", listOf("ar-1"), null, DREAM_FOLK, "2026-01-02T03:04:06Z") {
            listOf(song("tr-3", "Paper Boats", 1, 1, 200))
        },
        buildAlbum("al-3", "Les Heures Bleues", listOf("ar-2"), 2025, CHAMBER_POP, "2025-12-30T10:00:00Z") {
            listOf(
                song("tr-4", "Minuit Doux", 1, 1, 233, playCount = 5, played = "2026-03-10T08:00:00Z"),
                song("tr-5", "Fil de Soie", 2, 1, 198),
                song("tr-6", "Aube Pâle", 1, 2, 241, playCount = 1, played = "2026-01-15T09:30:00Z"),
                song("tr-7", "Retour au Port", 2, 2, 207)
            )
        },
        buildAlbum("al-4", "Deux Voix", listOf("ar-2", "ar-3"), 2023, CHAMBER_POP, "2025-12-29T10:00:00Z") {
            listOf(
                song(
                    "tr-8",
                    "Marée Haute",
                    1,
                    1,
                    215,
                    listOf("ar-2", "ar-3"),
                    playCount = 2,
                    played = "2026-02-20T18:00:00Z"
                ),
                song("tr-10", "Seul Phare", 2, 1, 190, listOf("ar-3"))
            )
        },
        buildAlbum("al-5", "Sans Titre Blanc", listOf("ar-4"), 2022, AMBIENT, "2025-12-28T10:00:00Z") {
            listOf(song("tr-11", "Page Blanche", 1, 1, 305))
        }
    )

    private val generated = (1..GENERATED_ALBUMS).map { index ->
        val number = index.toString().padStart(3, '0')
        val id = "al-g-$number"
        FakeAlbum(
            id = id,
            name = "Album $number",
            artistIds = listOf(artists[index % GENERATED_ARTISTS].id),
            year = 2000 + index % YEAR_SPAN,
            genre = GENRES[index % GENRES.size],
            created = Instant.parse("2025-12-27T10:00:00Z").minusSeconds(index * SECONDS_PER_DAY).toString(),
            songs = (1..2).map { track ->
                FakeSong(
                    "tr-g-$number-$track",
                    id,
                    "Piste $number-$track",
                    listOf(artists[index % GENERATED_ARTISTS].id),
                    track,
                    1,
                    180 + track
                )
            }
        )
    }

    val albums = handMade + generated

    val songs = albums.flatMap { it.songs }.sortedBy { songSortKey(it.id) }

    /**
     * The order of `getRandomSongs`: the unplayed songs shuffled with a fixed seed, and the four played ones slipped
     * in at fixed places, so the app has to sort them itself and the answer is the same on every run.
     */
    val randomOrder: List<FakeSong> = run {
        val unplayed = songs.filter { it.played == null }.shuffled(Random(RANDOM_SEED)).toMutableList()
        PLAYED_PLACES.forEach { (id, place) -> unplayed.add(place, songs.first { it.id == id }) }
        unplayed
    }

    val playlists = listOf(
        FakePlaylist("pl-1", "Soirées lentes", listOf("tr-4", "tr-1", "tr-8")),
        FakePlaylist("pl-2", "Route de nuit", listOf("tr-2", "tr-7"))
    )

    /** Albums the user played lately, in order, and the ones played the most. */
    private val recentIds = listOf("al-2", "al-1", "al-3")
    private val frequentIds = listOf("al-1", "al-3", "al-4")

    private val starredSongs = LinkedHashMap<String, String>()
    private val starredAlbums = LinkedHashMap<String, String>()
    private val starredArtists = LinkedHashMap<String, String>()
    private var stars = 0

    /** A new account: no play, no favorite, nothing played lately. */
    @Volatile
    var fresh = false

    fun artist(id: String) = artists.firstOrNull { it.id == id }

    fun album(id: String) = albums.firstOrNull { it.id == id }

    fun playlist(id: String) = playlists.firstOrNull { it.id == id }

    fun song(id: String) = songs.firstOrNull { it.id == id }

    fun albumsOf(artistId: String) = albums.filter { artistId in it.artistIds }

    fun genres(): List<String> = GENRES

    fun songsOfGenre(genre: String) = songs.filter { album(it.albumId)?.genre == genre }

    @Suppress("CyclomaticComplexMethod") // one branch per getAlbumList2 type
    fun albumList(type: String, genre: String?, fromYear: Int?, toYear: Int?): List<FakeAlbum>? = when (type) {
        "newest" -> albums.sortedByDescending { it.created }
        "recent" -> if (fresh) emptyList() else recentIds.mapNotNull(::album)
        "frequent" -> if (fresh) emptyList() else frequentIds.mapNotNull(::album)
        "random" -> albums.reversed()
        "starred" -> if (fresh) emptyList() else synchronized(this) { starredAlbums.keys.mapNotNull(::album) }
        "alphabeticalByName" -> albums.sortedBy { it.name.lowercase() }
        "alphabeticalByArtist" -> {
            val byArtist = compareBy<FakeAlbum>({ artistNames(it.artistIds).lowercase() }, { it.name.lowercase() })
            albums.sortedWith(byArtist)
        }
        "byYear" -> byYear(fromYear ?: 0, toYear ?: Int.MAX_VALUE)
        "byGenre" -> albums.filter { it.genre == genre }
        else -> null
    }

    private fun byYear(from: Int, to: Int): List<FakeAlbum> {
        val range = minOf(from, to)..maxOf(from, to)
        val inRange = albums.filter { it.year in range }
        return if (from <= to) inRange.sortedBy { it.year } else inRange.sortedByDescending { it.year }
    }

    /** Stars [id] of a [kind]; false when the id is unknown. */
    fun star(kind: Kind, id: String, on: Boolean): Boolean = synchronized(this) {
        val known = when (kind) {
            Kind.Song -> song(id) != null
            Kind.Album -> album(id) != null
            Kind.Artist -> artist(id) != null
        }
        if (!known) return false
        val map = when (kind) {
            Kind.Song -> starredSongs
            Kind.Album -> starredAlbums
            Kind.Artist -> starredArtists
        }
        if (!on) {
            map.remove(id)
        } else if (id !in map) {
            val at = Instant.parse(STAR_BASE).plusSeconds(stars++.toLong())
            map[id] = at.toString()
        }
        true
    }

    fun isStarred(kind: Kind, id: String): Boolean = synchronized(this) {
        when (kind) {
            Kind.Song -> id in starredSongs
            Kind.Album -> id in starredAlbums
            Kind.Artist -> id in starredArtists
        }
    }

    enum class Kind { Song, Album, Artist }

    // JSON ---------------------------------------------------------------------------------------------------------

    fun artistJson(artist: FakeArtist): JsonObject = buildJsonObject {
        put("id", artist.id)
        put("name", artist.name)
        put("albumCount", albumsOf(artist.id).size)
        if (artist.hasImage) put("coverArt", artist.id)
        starredAt(starredArtists, artist.id)?.let { put("starred", it) }
    }

    fun albumJson(album: FakeAlbum, withSongs: Boolean = false): JsonObject = buildJsonObject {
        put("id", album.id)
        put("name", album.name)
        put("artist", artistNames(album.artistIds.take(1)))
        put("artistId", album.artistIds.first())
        put("displayArtist", artistNames(album.artistIds))
        put("artists", refs(album.artistIds))
        album.year?.let { put("year", it) }
        put("genre", album.genre)
        putJsonArray("genres") { add(buildJsonObject { put("name", album.genre) }) }
        put("songCount", album.songs.size)
        put("duration", album.songs.sumOf { it.duration })
        val plays = album.songs.sumOf { playsOf(it) }
        if (plays > 0) put("playCount", plays)
        album.songs.mapNotNull { playedOf(it) }.maxOrNull()?.let { put("played", it) }
        put("created", album.created)
        put("coverArt", album.id)
        starredAt(starredAlbums, album.id)?.let { put("starred", it) }
        if (withSongs) put("song", JsonArray(album.songs.map(::songJson)))
    }

    fun songJson(song: FakeSong): JsonObject = buildJsonObject {
        val album = album(song.albumId)
        put("id", song.id)
        put("albumId", song.albumId)
        put("artistId", song.artistIds.first())
        put("title", song.title)
        put("artist", artistNames(song.artistIds.take(1)))
        put("displayArtist", artistNames(song.artistIds))
        put("artists", refs(song.artistIds))
        put("albumArtists", refs(album?.artistIds.orEmpty()))
        put("track", song.track)
        put("discNumber", song.disc)
        album?.year?.let { put("year", it) }
        album?.let {
            put("genre", it.genre)
            putJsonArray("genres") { add(buildJsonObject { put("name", it.genre) }) }
            put("created", it.created)
        }
        put("duration", song.duration)
        put("bitRate", BIT_RATE)
        put("suffix", "mp3")
        put("contentType", "audio/mpeg")
        put("size", song.duration * BYTES_PER_SECOND)
        if (playsOf(song) > 0) put("playCount", playsOf(song))
        playedOf(song)?.let { put("played", it) }
        put("coverArt", song.albumId)
        starredAt(starredSongs, song.id)?.let { put("starred", it) }
    }

    fun playlistJson(playlist: FakePlaylist, withEntries: Boolean = false): JsonObject = buildJsonObject {
        val songs = playlist.songIds.mapNotNull(::song)
        put("id", playlist.id)
        put("name", playlist.name)
        put("owner", "alice")
        put("public", false)
        put("songCount", songs.size)
        put("duration", songs.sumOf { it.duration })
        put("created", "2026-01-05T10:00:00Z")
        put("changed", "2026-01-06T10:00:00Z")
        put("coverArt", playlist.id)
        if (withEntries) put("entry", JsonArray(songs.map(::songJson)))
    }

    fun starredJson(): JsonObject = buildJsonObject {
        val (songIds, albumIds, artistIds) = synchronized(this@FakeCatalog) {
            if (fresh) {
                Triple(emptyList(), emptyList(), emptyList())
            } else {
                Triple(starredSongs.keys.toList(), starredAlbums.keys.toList(), starredArtists.keys.toList())
            }
        }
        if (artistIds.isNotEmpty()) put("artist", JsonArray(artistIds.mapNotNull(::artist).map(::artistJson)))
        if (albumIds.isNotEmpty()) put("album", JsonArray(albumIds.mapNotNull(::album).map { albumJson(it) }))
        if (songIds.isNotEmpty()) put("song", JsonArray(songIds.mapNotNull(::song).map(::songJson)))
    }

    private fun playsOf(song: FakeSong) = if (fresh) 0 else song.playCount

    private fun playedOf(song: FakeSong) = if (fresh) null else song.played

    private fun starredAt(map: Map<String, String>, id: String) = if (fresh) null else synchronized(this) { map[id] }

    private fun artistNames(ids: List<String>) = ids.mapNotNull(::artist).joinToString(" & ") { it.name }

    private fun refs(ids: List<String>): JsonElement = buildJsonArray {
        ids.mapNotNull(::artist).forEach {
            add(
                buildJsonObject {
                    put("id", it.id)
                    put("name", it.name)
                }
            )
        }
    }

    private fun songSortKey(id: String) =
        if (id.startsWith("tr-g-")) "z$id" else "a${id.removePrefix("tr-").padStart(4, '0')}"

    companion object {
        const val DREAM_FOLK = "Dream Folk"
        const val CHAMBER_POP = "Chamber Pop"
        const val AMBIENT = "Ambient"
        val GENRES = listOf(DREAM_FOLK, CHAMBER_POP, AMBIENT)

        private const val RANDOM_SEED = 24
        private val PLAYED_PLACES = listOf("tr-6" to 2, "tr-1" to 11, "tr-8" to 30, "tr-4" to 60)
        private const val GENERATED_ALBUMS = 120
        private const val GENERATED_ARTISTS = 3
        private const val YEAR_SPAN = 25
        private const val SECONDS_PER_DAY = 86_400L
        private const val STAR_BASE = "2026-03-01T00:00:00Z"
        private const val BIT_RATE = 320
        private const val BYTES_PER_SECOND = 40_000

        @Suppress("LongParameterList") // the fields of one invented album
        private fun buildAlbum(
            id: String,
            name: String,
            artistIds: List<String>,
            year: Int?,
            genre: String,
            created: String,
            songs: SongScope.() -> List<FakeSong>
        ) = FakeAlbum(id, name, artistIds, year, genre, created, SongScope(id, artistIds).songs())
    }
}
