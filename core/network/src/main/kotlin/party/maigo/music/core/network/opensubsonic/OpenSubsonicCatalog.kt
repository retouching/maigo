package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.AlbumListType
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.CatalogReader
import party.maigo.music.core.network.Extension
import party.maigo.music.core.network.ScanStatus
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.CatalogResponseDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

private const val CODE_GENERIC = 0
private const val CODE_NOT_AUTHORIZED = 50
private const val CODE_NOT_FOUND = 70

/**
 * The catalog reads of [OpenSubsonicProvider]: authenticated GETs to the saved base URL, with the JSON body
 * decoded as a stream.
 */
internal class OpenSubsonicCatalog(
    client: OkHttpClient,
    json: Json,
    private val auth: SubsonicAuth,
    private val dispatchers: DispatcherProvider
) : CatalogReader {
    private val calls = StreamedCalls(client, json)

    override suspend fun scanStatus(credentials: ServerCredentials): AppResult<ScanStatus?> =
        catalogCall<ScanStatus?>(credentials, "getScanStatus", onMissingEndpoint = { null }) { response ->
            response.scanStatus?.let { ScanStatus(it.scanning, it.count, it.lastScan?.let(::parseIsoMillis)) }
        }

    override suspend fun openSubsonicExtensions(credentials: ServerCredentials): AppResult<List<Extension>> =
        catalogCall(credentials, "getOpenSubsonicExtensions", onMissingEndpoint = { emptyList() }) { response ->
            response.openSubsonicExtensions.orEmpty().map { Extension(it.name, it.versions) }
        }

    override suspend fun searchPage(
        credentials: ServerCredentials,
        kind: CatalogKind,
        offset: Int,
        size: Int
    ): AppResult<CatalogPage> {
        fun count(of: CatalogKind) = if (of == kind) size else 0
        val params = listOf(
            "query" to "",
            "artistCount" to count(CatalogKind.Artist).toString(),
            "albumCount" to count(CatalogKind.Album).toString(),
            "songCount" to count(CatalogKind.Song).toString(),
            "${kind.name.lowercase()}Offset" to offset.toString()
        )
        return catalogCall(credentials, "search3", params) { response ->
            val result = response.searchResult3 ?: SearchResult3Dto()
            CatalogPage(artists = result.artist, albums = result.album, songs = result.song)
        }
    }

    override suspend fun albumList(
        credentials: ServerCredentials,
        type: AlbumListType,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>> = catalogCall(
        credentials,
        "getAlbumList2",
        listOf("type" to type.value, "size" to size.toString(), "offset" to offset.toString())
    ) { response -> response.albumList2?.album.orEmpty() }

    override suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto> =
        catalogCall(credentials, "getAlbum", listOf("id" to id)) { response ->
            response.album ?: throw UnsupportedPayload()
        }

    override suspend fun artistsIndexLastModified(credentials: ServerCredentials): AppResult<Long?> =
        catalogCall<Long?>(credentials, "getArtists", onMissingEndpoint = { null }) { response ->
            response.artists?.lastModified
        }

    override suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto> =
        catalogCall(credentials, "getStarred2") { response -> response.starred2 ?: Starred2Dto() }

    override suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>> =
        catalogCall(credentials, "getPlaylists") { response -> response.playlists?.playlist.orEmpty() }

    override suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto> =
        catalogCall(credentials, "getPlaylist", listOf("id" to id)) { response ->
            response.playlist ?: throw UnsupportedPayload()
        }

    /** The answer is `ok` but lacks the payload the call needs. */
    private class UnsupportedPayload : RuntimeException()

    /**
     * Catalog call to the saved base URL only: a redirect is an error, never followed. When the server has no
     * such endpoint (Subsonic code 0 or 70) and [onMissingEndpoint] is given, that value is the success result.
     */
    private suspend fun <T> catalogCall(
        credentials: ServerCredentials,
        endpoint: String,
        params: List<Pair<String, String>> = emptyList(),
        onMissingEndpoint: (() -> T)? = null,
        extract: (CatalogResponseDto) -> T
    ): AppResult<T> = withContext(dispatchers.io) {
        val base = credentials.baseUrl.toHttpUrlOrNull()
            ?: return@withContext AppResult.Failure(DomainError.InvalidUrl)
        try {
            val outcome = calls.execute(auth.signedRequest(base, credentials, endpoint, params))
            when (outcome) {
                is StreamedReply.Failed -> AppResult.Failure(outcome.error)
                is StreamedReply.Decoded -> {
                    val response = outcome.response
                    if (response.status == "ok") {
                        AppResult.Success(extract(response))
                    } else {
                        val code = response.error?.code
                        if (onMissingEndpoint != null && (code == CODE_GENERIC || code == CODE_NOT_FOUND)) {
                            AppResult.Success(onMissingEndpoint())
                        } else {
                            AppResult.Failure(mapCatalogError(code))
                        }
                    }
                }
            }
        } catch (e: IOException) {
            val failure = e as? CallFailure
            AppResult.Failure(mapIoError(failure?.original ?: e, failure?.handshakeCompleted ?: false))
        } catch (_: UnsupportedPayload) {
            AppResult.Failure(DomainError.UnsupportedServer)
        }
    }
}

private fun mapCatalogError(code: Int?): DomainError = when (code) {
    CODE_NOT_AUTHORIZED -> DomainError.Unauthorized
    CODE_NOT_FOUND -> DomainError.NotFound
    else -> mapApiError(code)
}

/** ISO 8601 instant (nanosecond precision allowed) to epoch milliseconds; `null` when it does not parse. */
internal fun parseIsoMillis(text: String): Long? = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    null
}
