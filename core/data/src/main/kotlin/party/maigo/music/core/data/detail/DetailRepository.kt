package party.maigo.music.core.data.detail

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.PlaylistDetail

/**
 * The album, artist and playlist pages, read from the cache. An `observe` flow emits null until the page was fetched
 * once, then the cached page and every later change (a star, a refresh). A `refresh` goes through the shared refresh
 * rules: fresh for 15 minutes unless forced, `NetworkUnavailable` offline without a call, `NotFound` when the server
 * has no such item, rejected credentials sign out, and pending favorites survive the write.
 */
interface DetailRepository {
    fun observeAlbum(serverId: String, id: String): Flow<AlbumDetail?>

    fun observeArtist(serverId: String, id: String): Flow<ArtistDetail?>

    fun observePlaylist(serverId: String, id: String): Flow<PlaylistDetail?>

    suspend fun refreshAlbum(serverId: String, id: String, force: Boolean): AppResult<Unit>

    suspend fun refreshArtist(serverId: String, id: String, force: Boolean): AppResult<Unit>

    suspend fun refreshPlaylist(serverId: String, id: String, force: Boolean): AppResult<Unit>
}
