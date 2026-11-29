package party.maigo.music.core.database.dao

import androidx.paging.PagingSource
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.library.LibraryQuery
import party.maigo.music.core.database.observe

/**
 * [LibraryDao] bound to whatever database [holder] currently holds. Flows restart on its generation; a paging source
 * belongs to the database it was made on, so pagers are built again on each [observeGeneration] value.
 */
@Suppress("TooManyFunctions") // mirrors every LibraryDao method
class HolderLibraryDao(private val holder: MaigoDatabaseHolder) : LibraryDao() {
    private val delegate: LibraryDao get() = holder.database.libraryDao()

    override fun observeGeneration(): Flow<Long> = holder.generation

    override fun albums(query: LibraryQuery): PagingSource<Int, LibraryAlbumRow> = delegate.albums(query)

    override fun artists(query: LibraryQuery): PagingSource<Int, LibraryArtistRow> = delegate.artists(query)

    override fun playlists(query: LibraryQuery): PagingSource<Int, LibraryPlaylistRow> = delegate.playlists(query)

    override fun tracks(query: LibraryQuery): PagingSource<Int, LibraryTrackRow> = delegate.tracks(query)

    override fun observeCount(query: LibraryQuery): Flow<Int> = holder.observe { it.libraryDao().observeCount(query) }

    override fun observeGenres(serverId: String): Flow<List<GenreEntity>> =
        holder.observe { it.libraryDao().observeGenres(serverId) }

    override fun observeIsEmpty(serverId: String, keys: List<String>): Flow<Boolean> =
        holder.observe { it.libraryDao().observeIsEmpty(serverId, keys) }

    override fun observeAnyFetched(serverId: String, keys: List<String>): Flow<Boolean> =
        holder.observe { it.libraryDao().observeAnyFetched(serverId, keys) }

    override fun observeComplete(serverId: String, keys: List<String>): Flow<Boolean> =
        holder.observe { it.libraryDao().observeComplete(serverId, keys) }

    override suspend fun entryIds(serverId: String, key: String): List<String> = delegate.entryIds(serverId, key)

    override suspend fun entryCount(serverId: String, key: String): Int = delegate.entryCount(serverId, key)

    override suspend fun restartParts(serverId: String, keys: List<String>) = delegate.restartParts(serverId, keys)

    override suspend fun writeGenres(serverId: String, genres: List<GenreEntity>, fetchedAt: Long) =
        delegate.writeGenres(serverId, genres, fetchedAt)

    @Suppress("LongParameterList") // mirrors LibraryDao.writePage
    override suspend fun writePage(
        serverId: String,
        key: String,
        rows: LibraryRows,
        position: Int,
        nextOffset: Int,
        endReached: Boolean,
        fetchedAt: Long,
        fresh: Boolean,
        clearsStars: Boolean
    ): Boolean =
        delegate.writePage(serverId, key, rows, position, nextOffset, endReached, fetchedAt, fresh, clearsStars)

    // Protected primitives are only reached through the delegate's own queries and transactions.
    override fun albumSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryAlbumRow> = error(UNUSED)

    override fun artistSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryArtistRow> = error(UNUSED)

    override fun playlistSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryPlaylistRow> = error(UNUSED)

    override fun trackSource(query: SupportSQLiteQuery): PagingSource<Int, LibraryTrackRow> = error(UNUSED)

    override fun countFlow(query: SupportSQLiteQuery): Flow<Int> = error(UNUSED)

    override fun isEmptyFlow(serverId: String, keys: List<String>): Flow<Boolean> = error(UNUSED)

    override fun anyFetchedFlow(serverId: String, keys: List<String>): Flow<Boolean> = error(UNUSED)

    override fun endedCountFlow(serverId: String, keys: List<String>): Flow<Int> = error(UNUSED)

    override suspend fun unstarUnlistedAlbums(serverId: String, key: String) = error(UNUSED)

    override suspend fun unstarUnlistedTracks(serverId: String, key: String) = error(UNUSED)

    override suspend fun fetchOf(serverId: String, key: String): PageFetchEntity? = error(UNUSED)

    override suspend fun listedBefore(serverId: String, key: String, position: Int, ids: List<String>): List<String> =
        error(UNUSED)

    override suspend fun deleteEntriesFrom(serverId: String, key: String, from: Int) = error(UNUSED)

    override suspend fun upsertEntries(entries: List<PageEntryEntity>) = error(UNUSED)

    override suspend fun upsertFetch(fetch: PageFetchEntity) = error(UNUSED)

    override suspend fun updateFetch(serverId: String, key: String, nextOffset: Int, endReached: Boolean) =
        error(UNUSED)

    override suspend fun markStale(serverId: String, key: String) = error(UNUSED)

    override suspend fun upsertGenres(genres: List<GenreEntity>) = error(UNUSED)

    override suspend fun upsertAlbums(albums: List<AlbumEntity>) = error(UNUSED)

    override suspend fun upsertArtists(artists: List<ArtistEntity>) = error(UNUSED)

    override suspend fun upsertPlaylists(playlists: List<PlaylistEntity>) = error(UNUSED)

    override suspend fun upsertTracks(tracks: List<TrackEntity>) = error(UNUSED)

    override suspend fun insertGenres(genres: List<GenreEntity>) = error(UNUSED)

    override suspend fun insertAlbumArtists(links: List<AlbumArtistEntity>) = error(UNUSED)

    override suspend fun insertAlbumGenres(links: List<AlbumGenreEntity>) = error(UNUSED)

    override suspend fun insertTrackArtists(links: List<TrackArtistEntity>) = error(UNUSED)

    override suspend fun insertTrackGenres(links: List<TrackGenreEntity>) = error(UNUSED)

    override suspend fun deleteAlbumArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteAlbumGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteTrackArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteTrackGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow> = error(UNUSED)

    override suspend fun storedPlaylistIds(serverId: String): List<String> = error(UNUSED)

    override suspend fun deletePlaylists(serverId: String, ids: List<String>) = error(UNUSED)

    override suspend fun applyPendingTrackStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingAlbumStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingArtistStars(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
