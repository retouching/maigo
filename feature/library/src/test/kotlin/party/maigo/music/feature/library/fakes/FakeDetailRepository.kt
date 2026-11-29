package party.maigo.music.feature.library.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.detail.DetailRepository
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.PlaylistDetail

/** A refresh as the view model asked for it. */
data class RefreshCall(val serverId: String, val id: String, val force: Boolean)

/** One cached album the test sets, null until its page was fetched; refreshes answer [results] in turn. */
class FakeDetailRepository : DetailRepository {
    val album = MutableStateFlow<AlbumDetail?>(null)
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

    override fun observeArtist(serverId: String, id: String): Flow<ArtistDetail?> = flowOf(null)

    override fun observePlaylist(serverId: String, id: String): Flow<PlaylistDetail?> = flowOf(null)

    override suspend fun refreshAlbum(serverId: String, id: String, force: Boolean): AppResult<Unit> {
        calls += RefreshCall(serverId, id, force)
        gate?.await()
        return if (results.size > 1) results.removeAt(0) else results.first()
    }

    override suspend fun refreshArtist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun refreshPlaylist(serverId: String, id: String, force: Boolean): AppResult<Unit> =
        AppResult.Success(Unit)
}
