package party.maigo.music.core.network.opensubsonic

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.FavoritesWriter
import party.maigo.music.core.network.LibraryBrowser
import party.maigo.music.core.network.StarKind
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistWithAlbumsDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/** Library browsing and favorites writes of [OpenSubsonicProvider]. */
internal class OpenSubsonicLibrary(
    client: OkHttpClient,
    json: Json,
    auth: SubsonicAuth,
    dispatchers: DispatcherProvider
) : LibraryBrowser,
    FavoritesWriter {
    private val caller = CatalogCaller(client, json, auth, dispatchers)

    override suspend fun artist(credentials: ServerCredentials, id: String): AppResult<ArtistWithAlbumsDto> =
        caller.call(credentials, "getArtist", listOf("id" to id)) { response ->
            response.artist ?: throw UnsupportedPayload()
        }

    override suspend fun artists(credentials: ServerCredentials): AppResult<List<ArtistDto>> =
        caller.call(credentials, "getArtists") { response ->
            response.artists?.index.orEmpty().flatMap { it.artist }
        }

    override suspend fun genres(credentials: ServerCredentials): AppResult<List<GenreDto>> =
        caller.call(credentials, "getGenres") { response -> response.genres?.genre.orEmpty() }

    override suspend fun songsByGenre(
        credentials: ServerCredentials,
        genre: String,
        count: Int,
        offset: Int
    ): AppResult<List<SongDto>> = caller.call(
        credentials,
        "getSongsByGenre",
        listOf("genre" to genre, "count" to count.toString(), "offset" to offset.toString())
    ) { response -> response.songsByGenre?.song.orEmpty() }

    override suspend fun search(
        credentials: ServerCredentials,
        query: String,
        artistCount: Int,
        albumCount: Int,
        songCount: Int
    ): AppResult<SearchResult3Dto> = caller.call(
        credentials,
        "search3",
        listOf(
            "query" to query,
            "artistCount" to artistCount.toString(),
            "albumCount" to albumCount.toString(),
            "songCount" to songCount.toString(),
            "artistOffset" to "0",
            "albumOffset" to "0",
            "songOffset" to "0"
        )
    ) { response -> response.searchResult3 ?: SearchResult3Dto() }

    override suspend fun star(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit> =
        caller.call(credentials, "star", listOf(kind.parameter to id)) { }

    override suspend fun unstar(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit> =
        caller.call(credentials, "unstar", listOf(kind.parameter to id)) { }
}

private val StarKind.parameter: String
    get() = when (this) {
        StarKind.Song -> "id"
        StarKind.Album -> "albumId"
        StarKind.Artist -> "artistId"
    }
