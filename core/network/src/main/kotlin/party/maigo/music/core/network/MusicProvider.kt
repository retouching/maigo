package party.maigo.music.core.network

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistWithAlbumsDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

/**
 * Backend abstraction: everything the app needs from a music server.
 */
interface MusicProvider :
    CatalogReader,
    LibraryBrowser,
    FavoritesWriter {
    /**
     * Checks that the server answers and the credentials are accepted. A redirect that only upgrades the
     * address to https (same host and path) is followed once; [PingResult.baseUrl] is then the https address.
     * Any other redirect fails with `RedirectNotFollowed`.
     */
    suspend fun ping(credentials: ServerCredentials): AppResult<PingResult>

    /**
     * The `getCoverArt` URL of [coverArtId] at [sizePx], on the saved base URL, with fresh auth parameters.
     * No network call. The URL holds the token: never log it, never use it as a cache key. `null` when the
     * saved base URL does not parse.
     */
    fun coverArtUrl(credentials: ServerCredentials, coverArtId: String, sizePx: Int): String?
}

/**
 * Catalog reads. They go only to the saved base URL, never follow a redirect (a 3xx is `RedirectNotFollowed`)
 * and read the JSON body as a stream, capped at 8 MiB per response (`ServerError` beyond that).
 */
interface CatalogReader {
    /** The library scan state; `null` when the server has no such endpoint (Subsonic code 0 or 70). */
    suspend fun scanStatus(credentials: ServerCredentials): AppResult<ScanStatus?>

    /** The OpenSubsonic extensions the server announces; empty when it has none or no such endpoint. */
    suspend fun openSubsonicExtensions(credentials: ServerCredentials): AppResult<List<Extension>>

    /** One page of an empty `search3` for [kind]: [size] items from [offset]. Fewer than [size] ends the stream. */
    suspend fun searchPage(
        credentials: ServerCredentials,
        kind: CatalogKind,
        offset: Int,
        size: Int
    ): AppResult<CatalogPage>

    /** One page of `getAlbumList2` for [query]: [size] albums from [offset]. */
    suspend fun albumList(
        credentials: ServerCredentials,
        query: AlbumListQuery,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>>

    /**
     * `getRandomSongs`: up to [size] songs drawn at random from the library, with their play count and last play date
     * when the server gives them. Empty when the library has none.
     */
    suspend fun randomSongs(credentials: ServerCredentials, size: Int): AppResult<List<SongDto>>

    /** Fallback: one album with its songs. */
    suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto>

    /** Every starred artist, album and song of the account, in one call. */
    suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto>

    /** The playlists of the account, without their entries. */
    suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>>

    /** One playlist with its entries. */
    suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto>
}

/**
 * Library browsing calls, with the same rules as [CatalogReader] (saved base URL only, no redirect, 8 MiB cap).
 * `NotFound` is code 70.
 */
interface LibraryBrowser {
    /** One artist with its albums (`getArtist`); `NotFound` when the server has no such artist (code 70). */
    suspend fun artist(credentials: ServerCredentials, id: String): AppResult<ArtistWithAlbumsDto>

    /** Every artist of the library (`getArtists`), the index letters flattened and `ignoredArticles` ignored. */
    suspend fun artists(credentials: ServerCredentials): AppResult<List<ArtistDto>>

    /** The genres of the library with their song and album counters (`getGenres`). */
    suspend fun genres(credentials: ServerCredentials): AppResult<List<GenreDto>>

    /** One page of the songs of [genre] (`getSongsByGenre`): [count] songs from [offset]. */
    suspend fun songsByGenre(
        credentials: ServerCredentials,
        genre: String,
        count: Int,
        offset: Int
    ): AppResult<List<SongDto>>

    /** `search3` for [query] (all offsets at 0), with at most the given number of artists, albums and songs. */
    suspend fun search(
        credentials: ServerCredentials,
        query: String,
        artistCount: Int,
        albumCount: Int,
        songCount: Int
    ): AppResult<SearchResult3Dto>
}

/**
 * Server writes on favorites. Like every call they go to the saved base URL only; errors: 40 `Unauthorized`,
 * 50 `Forbidden`, 70 `NotFound`.
 */
interface FavoritesWriter {
    /** Stars the [kind] item [id] (`star` with `id`, `albumId` or `artistId`). */
    suspend fun star(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit>

    /** Removes the star of the [kind] item [id] (`unstar`). */
    suspend fun unstar(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit>
}

/** What a star targets; it picks the request parameter (`id` for a song, `albumId`, `artistId`). */
enum class StarKind { Song, Album, Artist }

/** The `getAlbumList2` queries: the Subsonic [type] of each and, for some, the extra parameters it needs. */
sealed class AlbumListQuery(val type: String) {
    data object AlphabeticalByName : AlbumListQuery("alphabeticalByName")

    data object Recent : AlbumListQuery("recent")

    data object Frequent : AlbumListQuery("frequent")

    data object Newest : AlbumListQuery("newest")

    data object Random : AlbumListQuery("random")

    data object Starred : AlbumListQuery("starred")

    /** Albums released from [fromYear] to [toYear]; the server lists them backwards when [fromYear] is larger. */
    data class ByYear(val fromYear: Int, val toYear: Int) : AlbumListQuery("byYear")

    data class ByGenre(val genre: String) : AlbumListQuery("byGenre")
}

/** Which `search3` result list a page is read from. */
enum class CatalogKind { Artist, Album, Song }

/** One page of catalog items: only the list of the requested [CatalogKind] is filled. Network DTOs. */
data class CatalogPage(
    val artists: List<ArtistDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val songs: List<SongDto> = emptyList()
)

/** Library scan state; [lastScanMs] is the end of the last scan in epoch milliseconds, when known. */
data class ScanStatus(val scanning: Boolean, val count: Long, val lastScanMs: Long?)

/** An OpenSubsonic extension and the versions the server supports. */
data class Extension(val name: String, val versions: List<Int>)

/** A successful connection check: the server identity and the base URL that answered. */
data class PingResult(val info: ServerInfo, val baseUrl: String)
