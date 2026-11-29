package party.maigo.music.core.data.fakes

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.AlbumListType
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.CatalogPage
import party.maigo.music.core.network.Extension
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.PingResult
import party.maigo.music.core.network.ScanStatus
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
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

    override suspend fun searchPage(
        credentials: ServerCredentials,
        kind: CatalogKind,
        offset: Int,
        size: Int
    ): AppResult<CatalogPage> = unsupported

    /** Programmable album lists by type; a type without an entry answers "unsupported". */
    val albumLists = mutableMapOf<AlbumListType, AppResult<List<AlbumDto>>>()

    /** When set, every album list call suspends until it completes. */
    @Volatile
    var albumListGate: CompletableDeferred<Unit>? = null

    /** When true, the album list calls wait for the gate even if their caller is cancelled (a call already sent). */
    var albumListIgnoresCancellation = false

    val albumListRequests: MutableList<Triple<AlbumListType, Int, Int>> = CopyOnWriteArrayList()

    override suspend fun albumList(
        credentials: ServerCredentials,
        type: AlbumListType,
        size: Int,
        offset: Int
    ): AppResult<List<AlbumDto>> {
        albumListRequests += Triple(type, size, offset)
        albumListGate?.let { gate ->
            if (albumListIgnoresCancellation) withContext(NonCancellable) { gate.await() } else gate.await()
        }
        return albumLists[type] ?: unsupported
    }

    override fun coverArtUrl(credentials: ServerCredentials, coverArtId: String, sizePx: Int): String? =
        credentials.baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegments("rest/getCoverArt.view")
            ?.addQueryParameter("id", coverArtId)
            ?.addQueryParameter("size", sizePx.toString())
            ?.build()
            ?.toString()

    override suspend fun album(credentials: ServerCredentials, id: String): AppResult<AlbumWithSongsDto> = unsupported

    override suspend fun artistsIndexLastModified(credentials: ServerCredentials): AppResult<Long?> = unsupported

    /** Programmable favorites and playlists; unset answers "unsupported". */
    var starredResult: AppResult<Starred2Dto> = unsupported

    var playlistsResult: AppResult<List<PlaylistDto>> = unsupported

    private val starred = AtomicInteger()
    private val playlists = AtomicInteger()

    val starredCalls: Int get() = starred.get()
    val playlistsCalls: Int get() = playlists.get()

    override suspend fun starred(credentials: ServerCredentials): AppResult<Starred2Dto> {
        starred.incrementAndGet()
        return starredResult
    }

    override suspend fun playlists(credentials: ServerCredentials): AppResult<List<PlaylistDto>> {
        playlists.incrementAndGet()
        return playlistsResult
    }

    override suspend fun playlist(credentials: ServerCredentials, id: String): AppResult<PlaylistWithEntriesDto> =
        unsupported
}
