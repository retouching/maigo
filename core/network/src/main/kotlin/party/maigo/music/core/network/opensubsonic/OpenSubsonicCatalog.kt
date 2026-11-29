package party.maigo.music.core.network.opensubsonic

import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.CatalogReader
import party.maigo.music.core.network.Extension
import party.maigo.music.core.network.ScanStatus
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

/**
 * The catalog reads of [OpenSubsonicProvider]: authenticated GETs to the saved base URL, with the JSON body
 * decoded as a stream.
 */
internal class OpenSubsonicCatalog(
    client: OkHttpClient,
    json: Json,
    auth: SubsonicAuth,
    dispatchers: DispatcherProvider
) : CatalogReader {
    private val caller = CatalogCaller(client, json, auth, dispatchers)

    override suspend fun scanStatus(credentials: ServerCredentials): AppResult<ScanStatus?> =
        caller.call<ScanStatus?>(credentials, "getScanStatus", onMissingEndpoint = { null }) { response ->
            response.scanStatus?.let { ScanStatus(it.scanning, it.count, it.lastScan?.let(::parseIsoMillis)) }
        }

    override suspend fun openSubsonicExtensions(credentials: ServerCredentials): AppResult<List<Extension>> =
        caller.call(credentials, "getOpenSubsonicExtensions", onMissingEndpoint = { emptyList() }) { response ->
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
        return caller.call(credentials, "search3", params) { response ->
            val result = response.searchResult3 ?: SearchResult3Dto()
            CatalogPage(artists = result.artist, albums = result.album, songs = result.song)
        }
    }

    override suspend fun albumList(
        credentials: ServerCredentials,
        query: AlbumListQuery,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>> {
        val params = listOf("type" to query.type, "size" to size.toString(), "offset" to offset.toString()) +
            when (query) {
                is AlbumListQuery.ByYear ->
                    listOf("fromYear" to query.fromYear.toString(), "toYear" to query.toYear.toString())
                is AlbumListQuery.ByGenre -> listOf("genre" to query.genre)
                else -> emptyList()
            }
        return caller.call(credentials, "getAlbumList2", params) { response ->
            response.albumList2?.album.orEmpty()
        }
    }

    override suspend fun randomSongs(credentials: ServerCredentials, size: Int): AppResult<List<SongDto>> =
        caller.call(credentials, "getRandomSongs", listOf("size" to size.toString())) { response ->
            response.randomSongs?.song.orEmpty()
        }

    override suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto> =
        caller.call(credentials, "getAlbum", listOf("id" to id)) { response ->
            response.album ?: throw UnsupportedPayload()
        }

    override suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto> =
        caller.call(credentials, "getStarred2") { response -> response.starred2 ?: Starred2Dto() }

    override suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>> =
        caller.call(credentials, "getPlaylists") { response -> response.playlists?.playlist.orEmpty() }

    override suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto> =
        caller.call(credentials, "getPlaylist", listOf("id" to id)) { response ->
            response.playlist ?: throw UnsupportedPayload()
        }
}

/** ISO 8601 instant (nanosecond precision allowed) to epoch milliseconds; `null` when it does not parse. */
internal fun parseIsoMillis(text: String): Long? = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    null
}
