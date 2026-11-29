package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import party.maigo.music.core.database.MaigoDatabaseHolder

/** [StorageDao] bound to whatever database [holder] currently holds. */
@Suppress("TooManyFunctions") // mirrors every StorageDao statement
class HolderStorageDao(private val holder: MaigoDatabaseHolder) : StorageDao() {
    private val delegate: StorageDao get() = holder.database.storageDao()

    override suspend fun usedBytes(): Long = delegate.usedBytes()

    override suspend fun clearCatalog(serverId: String) = delegate.clearCatalog(serverId)

    // Protected primitives are only reached through the delegate's own transactions.
    override suspend fun pragma(query: SupportSQLiteQuery): Long = error(UNUSED)

    override suspend fun deletePageEntries(serverId: String) = error(UNUSED)

    override suspend fun deletePageFetches(serverId: String) = error(UNUSED)

    override suspend fun deleteHomeListEntries(serverId: String) = error(UNUSED)

    override suspend fun deleteHomeLists(serverId: String) = error(UNUSED)

    override suspend fun deletePlaylistTracks(serverId: String) = error(UNUSED)

    override suspend fun deletePlaylists(serverId: String) = error(UNUSED)

    override suspend fun deleteTrackArtists(serverId: String) = error(UNUSED)

    override suspend fun deleteAlbumArtists(serverId: String) = error(UNUSED)

    override suspend fun deleteTrackGenres(serverId: String) = error(UNUSED)

    override suspend fun deleteAlbumGenres(serverId: String) = error(UNUSED)

    override suspend fun deleteGenres(serverId: String) = error(UNUSED)

    override suspend fun deleteTracks(serverId: String) = error(UNUSED)

    override suspend fun deleteAlbums(serverId: String) = error(UNUSED)

    override suspend fun deleteArtists(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
