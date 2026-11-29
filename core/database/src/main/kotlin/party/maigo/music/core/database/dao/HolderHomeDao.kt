package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.observe

/** [HomeDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every HomeDao method
class HolderHomeDao(private val holder: MaigoDatabaseHolder) : HomeDao() {
    private val delegate: HomeDao get() = holder.database.homeDao()

    override suspend fun replaceList(
        serverId: String,
        list: String,
        fetchedAt: Long,
        albums: List<AlbumWrite>,
        entries: List<HomeListEntryEntity>
    ) = delegate.replaceList(serverId, list, fetchedAt, albums, entries)

    override suspend fun writeHome(
        serverId: String,
        fetchedAt: Long,
        lists: List<HomeListWrite>,
        playlists: List<PlaylistEntity>,
        starred: HomeStarredWrite,
        browse: HomeBrowseWrite,
        fresh: Boolean,
        picks: HomePicksWrite?
    ) = delegate.writeHome(serverId, fetchedAt, lists, playlists, starred, browse, fresh, picks)

    override suspend fun snapshot(serverId: String, rowSize: Int, playlistLimit: Int, genreLimit: Int, listLimit: Int) =
        delegate.snapshot(serverId, rowSize, playlistLimit, genreLimit, listLimit)

    override suspend fun clearStarred(serverId: String) = delegate.clearStarred(serverId)

    override fun observeHomeInvalidation(serverId: String): Flow<Unit> =
        holder.observe { it.homeDao().observeHomeInvalidation(serverId) }

    override fun observeLists(serverId: String): Flow<List<HomeListEntity>> =
        holder.observe { it.homeDao().observeLists(serverId) }

    // Protected primitives are only reached through the delegate's own transactions.
    override fun observeHomeTables(query: SupportSQLiteQuery): Flow<Int> = error(UNUSED)

    override suspend fun writtenGenreNames(serverId: String): List<String> = error(UNUSED)

    override suspend fun firstAlbumArtists(serverId: String, albumIds: List<String>): List<AlbumArtistEntity> =
        error(UNUSED)

    override suspend fun mainGenres(serverId: String, limit: Int) = error(UNUSED)

    override suspend fun homeArtists(serverId: String, key: String, limit: Int) = error(UNUSED)

    override suspend fun upsertGenres(genres: List<GenreEntity>) = error(UNUSED)

    override suspend fun upsertPageEntries(entries: List<PageEntryEntity>) = error(UNUSED)

    override suspend fun deletePageEntriesOf(serverId: String, key: String) = error(UNUSED)

    override suspend fun deleteGenreEntries(serverId: String) = error(UNUSED)

    override suspend fun deleteGenreHeaders(serverId: String) = error(UNUSED)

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

    override suspend fun listAlbums(serverId: String, list: String, limit: Int) = error(UNUSED)

    override suspend fun listPicks(serverId: String, key: String, limit: Int) = error(UNUSED)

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

    override suspend fun applyPendingTrackStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingAlbumStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingArtistStars(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
