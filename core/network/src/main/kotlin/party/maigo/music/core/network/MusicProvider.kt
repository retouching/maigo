package party.maigo.music.core.network

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

/**
 * Backend abstraction: everything the app needs from a music server.
 */
interface MusicProvider : CatalogReader {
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

    /** One page of `getAlbumList2` of the given [type]: [size] albums from [offset]. */
    suspend fun albumList(
        credentials: ServerCredentials,
        type: AlbumListType,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>>

    /** Fallback: one album with its songs. */
    suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto>

    /** `getArtists.lastModified` in milliseconds, or `null` when the server does not give it. */
    suspend fun artistsIndexLastModified(credentials: ServerCredentials): AppResult<Long?>

    /** Every starred artist, album and song of the account, in one call. */
    suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto>

    /** The playlists of the account, without their entries. */
    suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>>

    /** One playlist with its entries. */
    suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto>
}

/** The `getAlbumList2` list kinds, with the Subsonic `type` value of each. */
enum class AlbumListType(val value: String) {
    AlphabeticalByName("alphabeticalByName"),
    Recent("recent"),
    Frequent("frequent"),
    Newest("newest")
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
