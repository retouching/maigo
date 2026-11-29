package party.maigo.music.core.data.fakes

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.Extension
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.PingResult
import party.maigo.music.core.network.ScanStatus
import party.maigo.music.core.network.StarKind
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

class FakeMusicProvider(
    var result: AppResult<ServerInfo> = AppResult.Success(
        ServerInfo(serverType = "navidrome", serverVersion = "0.55.0", apiVersion = "1.16.1", openSubsonic = true)
    )
) : MusicProvider {
    /** When set, the ping answers from this address, as after a redirect to https. */
    var answeringBaseUrl: String? = null

    val pings = mutableListOf<ServerCredentials>()

    override suspend fun ping(credentials: ServerCredentials): AppResult<PingResult> {
        pings += credentials
        return when (val reply = result) {
            is AppResult.Success -> AppResult.Success(PingResult(reply.value, answeringBaseUrl ?: credentials.baseUrl))
            is AppResult.Failure -> reply
        }
    }

    // Catalog reads are not exercised by the server repository tests: they answer "unsupported".
    private val unsupported = AppResult.Failure(DomainError.UnsupportedServer)

    override suspend fun scanStatus(credentials: ServerCredentials): AppResult<ScanStatus?> = unsupported

    override suspend fun openSubsonicExtensions(credentials: ServerCredentials): AppResult<List<Extension>> =
        unsupported

    /** Answers the empty `search3` pages by kind, offset and size; unset answers "unsupported". */
    @Volatile
    var searchPageAnswer: ((CatalogKind, Int, Int) -> AppResult<CatalogPage>)? = null

    override suspend fun searchPage(
        credentials: ServerCredentials,
        kind: CatalogKind,
        offset: Int,
        size: Int
    ): AppResult<CatalogPage> {
        callLog += listOf("searchPage", kind, offset, size)
        return searchPageAnswer?.invoke(kind, offset, size) ?: unsupported
    }

    /** Programmable album lists by type; a type without an entry answers "unsupported". */
    val albumLists = mutableMapOf<AlbumListQuery, AppResult<List<AlbumDto>>>()

    /** When set, every album list call suspends until it completes. */
    @Volatile
    var albumListGate: CompletableDeferred<Unit>? = null

    /** When true, the album list calls wait for the gate even if their caller is cancelled (a call already sent). */
    var albumListIgnoresCancellation = false

    val albumListRequests: MutableList<Triple<AlbumListQuery, Int, Int>> = CopyOnWriteArrayList()

    /** When set, answers every album list by query, size and offset, before [albumLists]. */
    @Volatile
    var albumListAnswer: ((AlbumListQuery, Int, Int) -> AppResult<List<AlbumDto>>?)? = null

    override suspend fun albumList(
        credentials: ServerCredentials,
        query: AlbumListQuery,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>> {
        albumListRequests += Triple(query, size, offset)
        albumListGate?.let { gate ->
            if (albumListIgnoresCancellation) withContext(NonCancellable) { gate.await() } else gate.await()
        }
        return albumListAnswer?.invoke(query, size, offset) ?: albumLists[query] ?: unsupported
    }

    /** The answer of `getRandomSongs` (an empty library by default) and the sizes asked, in order. */
    @Volatile
    var randomSongsResult: AppResult<List<SongDto>> = AppResult.Success(emptyList())
    val randomSongsRequests: MutableList<Int> = CopyOnWriteArrayList()

    override suspend fun randomSongs(credentials: ServerCredentials, size: Int): AppResult<List<SongDto>> {
        randomSongsRequests += size
        return randomSongsResult
    }

    override fun coverArtUrl(credentials: ServerCredentials, coverArtId: String, sizePx: Int): String? =
        credentials.baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegments("rest/getCoverArt.view")
            ?.addQueryParameter("id", coverArtId)
            ?.addQueryParameter("size", sizePx.toString())
            ?.build()
            ?.toString()

    /** Per-id answers of `getAlbum` and `getPlaylist`; an id without an entry answers "unsupported". */
    val albumResults = mutableMapOf<String, Programmed<AlbumWithSongsDto>>()
    val playlistResults = mutableMapOf<String, Programmed<PlaylistWithEntriesDto>>()

    override suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto> {
        callLog += listOf("album", id)
        return albumResults[id]?.answer() ?: unsupported
    }

    /** Programmable favorites and playlists; unset answers "unsupported". */
    var starredResult: AppResult<Starred2Dto> = unsupported

    var playlistsResult: AppResult<List<PlaylistDto>> = unsupported

    private val starred = AtomicInteger()
    private val playlists = AtomicInteger()

    val starredCalls: Int get() = starred.get()
    val playlistsCalls: Int get() = playlists.get()

    /** When set, [starred] reads [starredResult] at once (the server's state at the call), then waits for it. */
    @Volatile
    var starredGate: CompletableDeferred<Unit>? = null

    override suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto> {
        starred.incrementAndGet()
        val answer = starredResult
        starredGate?.await()
        return answer
    }

    override suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>> {
        playlists.incrementAndGet()
        return playlistsResult
    }

    override suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto> {
        callLog += listOf("playlist", id)
        return playlistResults[id]?.answer() ?: unsupported
    }

    /** One programmable call: its answer ([result], "unsupported" until set) and an optional [delayMs] first. */
    class Programmed<T>(var result: AppResult<T>) {
        /** Virtual milliseconds the call suspends before it answers. */
        var delayMs: Long = 0

        /** When set, the call reads [result] at once (the server's state at the call), then waits for it. */
        @Volatile
        var gate: CompletableDeferred<Unit>? = null

        /** When true, the call waits for the gate even if its caller is cancelled (a call already sent). */
        var ignoresCancellation = false

        suspend fun answer(): AppResult<T> {
            if (delayMs > 0) delay(delayMs)
            val answer = result
            gate?.let { if (ignoresCancellation) withContext(NonCancellable) { it.await() } else it.await() }
            return answer
        }

        /** Makes the call fail with [error]. */
        fun fail(error: DomainError) {
            result = AppResult.Failure(error)
        }

        /** Makes the call succeed with [value]. */
        fun succeed(value: T) {
            result = AppResult.Success(value)
        }
    }

    /** Every call of the navigation set, in order: `name`, then its arguments (credentials left out). */
    val callLog: MutableList<List<Any?>> = CopyOnWriteArrayList()

    val artistResults = mutableMapOf<String, Programmed<ArtistWithAlbumsDto>>()
    val artistsResult = Programmed<List<ArtistDto>>(unsupported)
    val genresResult = Programmed<List<GenreDto>>(unsupported)
    val songsByGenreResult = Programmed<List<SongDto>>(unsupported)

    /** When set, answers `getSongsByGenre` by genre, count and offset instead of [songsByGenreResult]. */
    @Volatile
    var songsByGenreAnswer: ((String, Int, Int) -> AppResult<List<SongDto>>)? = null
    val searchResult = Programmed<SearchResult3Dto>(unsupported)
    val starResult = Programmed(AppResult.Success(Unit) as AppResult<Unit>)
    val unstarResult = Programmed(AppResult.Success(Unit) as AppResult<Unit>)

    /** Per-item answers of `star` and `unstar`, by id; an id without an entry uses [starResult] / [unstarResult]. */
    val starResultsById = mutableMapOf<String, Programmed<Unit>>()
    val unstarResultsById = mutableMapOf<String, Programmed<Unit>>()

    override suspend fun artist(credentials: ServerCredentials, id: String): AppResult<ArtistWithAlbumsDto> {
        callLog += listOf("artist", id)
        return artistResults[id]?.answer() ?: unsupported
    }

    override suspend fun artists(credentials: ServerCredentials): AppResult<List<ArtistDto>> {
        callLog += listOf("artists")
        return artistsResult.answer()
    }

    override suspend fun genres(credentials: ServerCredentials): AppResult<List<GenreDto>> {
        callLog += listOf("genres")
        return genresResult.answer()
    }

    override suspend fun songsByGenre(
        credentials: ServerCredentials,
        genre: String,
        count: Int,
        offset: Int
    ): AppResult<List<SongDto>> {
        callLog += listOf("songsByGenre", genre, count, offset)
        val answer = songsByGenreResult.answer()
        return songsByGenreAnswer?.invoke(genre, count, offset) ?: answer
    }

    override suspend fun search(
        credentials: ServerCredentials,
        query: String,
        artistCount: Int,
        albumCount: Int,
        songCount: Int
    ): AppResult<SearchResult3Dto> {
        callLog += listOf("search", query, artistCount, albumCount, songCount)
        return searchResult.answer()
    }

    override suspend fun star(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit> {
        callLog += listOf("star", kind, id)
        return (starResultsById[id] ?: starResult).answer()
    }

    override suspend fun unstar(credentials: ServerCredentials, kind: StarKind, id: String): AppResult<Unit> {
        callLog += listOf("unstar", kind, id)
        return (unstarResultsById[id] ?: unstarResult).answer()
    }
}
