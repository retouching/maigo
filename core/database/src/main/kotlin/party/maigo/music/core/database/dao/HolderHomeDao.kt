package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.observe

/** [HomeDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every HomeDao method
class HolderHomeDao(private val holder: MaigoDatabaseHolder) : HomeDao() {
    private val delegate: HomeDao get() = holder.database.homeDao()

    override suspend fun replaceList(
        serverId: String,
        list: String,
        fetchedAt: Long,
        albums: List<AlbumEntity>,
        entries: List<HomeListEntryEntity>
    ) = delegate.replaceList(serverId, list, fetchedAt, albums, entries)

    override suspend fun writeHome(
        serverId: String,
        fetchedAt: Long,
        lists: List<HomeListWrite>,
        playlists: List<PlaylistEntity>,
        starred: HomeStarredWrite
    ) = delegate.writeHome(serverId, fetchedAt, lists, playlists, starred)

    override suspend fun snapshot(serverId: String, rowSize: Int, playlistLimit: Int) =
        delegate.snapshot(serverId, rowSize, playlistLimit)

    override suspend fun clearStarred(serverId: String) = delegate.clearStarred(serverId)

    override fun observeHomeInvalidation(serverId: String): Flow<Unit> =
        holder.observe { it.homeDao().observeHomeInvalidation(serverId) }

    override fun observeListAlbums(serverId: String, list: String, limit: Int): Flow<List<AlbumEntity>> =
        holder.observe { it.homeDao().observeListAlbums(serverId, list, limit) }

    override fun observeLists(serverId: String): Flow<List<HomeListEntity>> =
        holder.observe { it.homeDao().observeLists(serverId) }

    override fun observeRecentPlaylists(serverId: String, limit: Int): Flow<List<PlaylistEntity>> =
        holder.observe { it.homeDao().observeRecentPlaylists(serverId, limit) }

    override fun observeStarredTrackCount(serverId: String): Flow<Int> =
        holder.observe { it.homeDao().observeStarredTrackCount(serverId) }

    // Protected primitives are only reached through the delegate's own transactions.
    override fun observeHomeTables(query: SupportSQLiteQuery): Flow<Int> = error(UNUSED)

    override suspend fun listAlbums(serverId: String, list: String, limit: Int) = error(UNUSED)

    override suspend fun listHeaders(serverId: String) = error(UNUSED)

    override suspend fun recentPlaylists(serverId: String, limit: Int) = error(UNUSED)

    override suspend fun starredTrackCount(serverId: String) = error(UNUSED)

    override suspend fun upsertAlbums(albums: List<AlbumEntity>) = error(UNUSED)

    override suspend fun upsertArtists(artists: List<ArtistEntity>) = error(UNUSED)

    override suspend fun upsertTracks(tracks: List<TrackEntity>) = error(UNUSED)

    override suspend fun upsertPlaylists(playlists: List<PlaylistEntity>) = error(UNUSED)

    override suspend fun upsertList(list: HomeListEntity) = error(UNUSED)

    override suspend fun insertEntries(entries: List<HomeListEntryEntity>) = error(UNUSED)

    override suspend fun deleteEntriesOf(serverId: String, list: String) = error(UNUSED)

    override suspend fun deleteMissingPlaylists(serverId: String, keepIds: List<String>) = error(UNUSED)

    override suspend fun clearStarredTracks(serverId: String) = error(UNUSED)

    override suspend fun clearStarredAlbums(serverId: String) = error(UNUSED)

    override suspend fun clearStarredArtists(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
