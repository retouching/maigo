package party.maigo.music.core.database.dao

import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity

/** [PlaylistDao] bound to whatever database [holder] currently holds. */
class HolderPlaylistDao(private val holder: MaigoDatabaseHolder) : PlaylistDao() {
    private val delegate: PlaylistDao get() = holder.database.playlistDao()

    override suspend fun replacePlaylist(playlist: PlaylistEntity, tracks: List<PlaylistTrackEntity>) =
        delegate.replacePlaylist(playlist, tracks)

    override suspend fun upsertPlaylists(playlists: List<PlaylistEntity>) = delegate.upsertPlaylists(playlists)

    override suspend fun deleteMissing(serverId: String, keepIds: List<String>) =
        delegate.deleteMissing(serverId, keepIds)

    override suspend fun getPlaylists(serverId: String) = delegate.getPlaylists(serverId)

    override suspend fun getTracks(serverId: String, playlistId: String) = delegate.getTracks(serverId, playlistId)

    override suspend fun upsertPlaylist(playlist: PlaylistEntity) = error(UNUSED)

    override suspend fun deleteTracksOf(serverId: String, playlistId: String) = error(UNUSED)

    override suspend fun insertTracks(tracks: List<PlaylistTrackEntity>) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
