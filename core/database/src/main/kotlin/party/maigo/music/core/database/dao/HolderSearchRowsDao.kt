package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.observe

/** [SearchRowsDao] bound to whatever database [holder] currently holds. The flow restarts on its generation. */
@Suppress("TooManyFunctions") // mirrors every SearchRowsDao method
class HolderSearchRowsDao(private val holder: MaigoDatabaseHolder) : SearchRowsDao() {
    private val delegate: SearchRowsDao get() = holder.database.searchRowsDao()

    override fun observeInvalidation(): Flow<Unit> = holder.observe { it.searchRowsDao().observeInvalidation() }

    override suspend fun rows(
        serverId: String,
        trackIds: List<String>,
        albumIds: List<String>,
        artistIds: List<String>
    ): SearchRows = delegate.rows(serverId, trackIds, albumIds, artistIds)

    override suspend fun write(
        serverId: String,
        artists: List<ArtistEntity>,
        albums: List<AlbumWrite>,
        tracks: List<TrackWrite>
    ) = delegate.write(serverId, artists, albums, tracks)

    // Protected primitives are only reached through the delegate's own queries and transactions.
    override fun observeTables(query: SupportSQLiteQuery): Flow<Int> = error(UNUSED)

    override suspend fun tracksById(serverId: String, ids: List<String>): List<TrackEntity> = error(UNUSED)

    override suspend fun albumsById(serverId: String, ids: List<String>): List<AlbumEntity> = error(UNUSED)

    override suspend fun artistsById(serverId: String, ids: List<String>): List<ArtistEntity> = error(UNUSED)

    override suspend fun trackArtistsOf(serverId: String, ids: List<String>): List<TrackArtistEntity> = error(UNUSED)

    override suspend fun albumArtistsOf(serverId: String, ids: List<String>): List<AlbumArtistEntity> = error(UNUSED)

    override suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow> = error(UNUSED)

    override suspend fun upsertArtists(artists: List<ArtistEntity>) = error(UNUSED)

    override suspend fun upsertAlbums(albums: List<AlbumEntity>) = error(UNUSED)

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

    override suspend fun applyPendingTrackStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingAlbumStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingArtistStars(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
