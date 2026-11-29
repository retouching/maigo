package party.maigo.music.feature.library.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.detail.DetailRepository
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.PlaylistDetail

/** A refresh as the view model asked for it. */
data class RefreshCall(val serverId: String, val id: String, val force: Boolean)

/**
 * The cached album, artist and playlist the test sets, null until the page was fetched; refreshes answer [results]
 * in turn.
 */
class FakeDetailRepository : DetailRepository {
    val album = MutableStateFlow<AlbumDetail?>(null)
    val artist = MutableStateFlow<ArtistDetail?>(null)
    val playlist = MutableStateFlow<PlaylistDetail?>(null)
    val observed = CopyOnWriteArrayList<Pair<String, String>>()
    val calls = CopyOnWriteArrayList<RefreshCall>()

    /** What the next refreshes answer. Each call takes the first entry, the last one repeats. */
    var results: MutableList<AppResult<Unit>> = mutableListOf(AppResult.Success(Unit))

    /** When set, `refresh` suspends until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    override fun observeAlbum(serverId: String, id: String): Flow<AlbumDetail?> {
        observed += serverId to id
        return album
    }

    override fun observeArtist(serverId: String, id: String): Flow<ArtistDetail?> {
        observed += serverId to id
        return artist
    }

    override fun observePlaylist(serverId: String, id: String): Flow<PlaylistDetail?> {
        observed += serverId to id
        return playlist
    }

    override suspend fun refreshAlbum(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        answer(serverId, id, force)

    override suspend fun refreshArtist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        answer(serverId, id, force)

    override suspend fun refreshPlaylist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        answer(serverId, id, force)

    private suspend fun answer(serverId: String, id: String, force: Boolean): AppResult<Unit> {
        calls += RefreshCall(serverId, id, force)
        gate?.await()
        return if (results.size > 1) results.removeAt(0) else results.first()
    }
}
