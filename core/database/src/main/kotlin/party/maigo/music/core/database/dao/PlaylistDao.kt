package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity

/**
 * Playlist writes by whole rows. Not provided to Hilt: it ignores the stars still waiting in the outbox, so only the
 * Room tests use it; production writes go through [DetailDao] and [LibraryDao], which apply the pending stars.
 */
@Dao
abstract class PlaylistDao {
    /** Writes [playlist] and replaces its entries with [tracks], in one transaction. */
    @Transaction
    open suspend fun replacePlaylist(playlist: PlaylistEntity, tracks: List<PlaylistTrackEntity>) {
        upsertPlaylist(playlist)
        deleteTracksOf(playlist.serverId, playlist.id)
        insertTracks(tracks)
    }

    /** Upserts playlist headers without touching their entries, in one transaction. */
    @Upsert
    abstract suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    /** Deletes the playlists of [serverId] whose id is not in [keepIds], with their entries. */
    @Query("DELETE FROM playlists WHERE server_id = :serverId AND id NOT IN (:keepIds)")
    abstract suspend fun deleteMissing(serverId: String, keepIds: List<String>)

    @Query("SELECT * FROM playlists WHERE server_id = :serverId ORDER BY id")
    abstract suspend fun getPlaylists(serverId: String): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks WHERE server_id = :serverId AND playlist_id = :playlistId ORDER BY position")
    abstract suspend fun getTracks(serverId: String, playlistId: String): List<PlaylistTrackEntity>

    @Upsert
    protected abstract suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlist_tracks WHERE server_id = :serverId AND playlist_id = :playlistId")
    protected abstract suspend fun deleteTracksOf(serverId: String, playlistId: String)

    @Upsert
    protected abstract suspend fun insertTracks(tracks: List<PlaylistTrackEntity>)
}
