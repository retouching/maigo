package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.observe

/** [DetailDao] bound to whatever database [holder] currently holds. The flow restarts on its generation. */
@Suppress("TooManyFunctions") // mirrors every DetailDao method
class HolderDetailDao(private val holder: MaigoDatabaseHolder) : DetailDao() {
    private val delegate: DetailDao get() = holder.database.detailDao()

    override fun observeInvalidation(): Flow<Unit> = holder.observe { it.detailDao().observeInvalidation() }

    override suspend fun albumSnapshot(serverId: String, id: String) = delegate.albumSnapshot(serverId, id)

    override suspend fun artistSnapshot(serverId: String, id: String) = delegate.artistSnapshot(serverId, id)

    override suspend fun playlistSnapshot(serverId: String, id: String) = delegate.playlistSnapshot(serverId, id)

    @Suppress("LongParameterList") // mirrors DetailDao.writeAlbum
    override suspend fun writeAlbum(
        serverId: String,
        album: AlbumWrite,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean
    ) = delegate.writeAlbum(serverId, album, tracks, fetchedAt, fresh)

    @Suppress("LongParameterList") // mirrors DetailDao.writeArtist
    override suspend fun writeArtist(
        serverId: String,
        artist: ArtistEntity,
        albums: List<AlbumWrite>,
        fetchedAt: Long,
        fresh: Boolean
    ) = delegate.writeArtist(serverId, artist, albums, fetchedAt, fresh)

    @Suppress("LongParameterList") // mirrors DetailDao.writePlaylist
    override suspend fun writePlaylist(
        serverId: String,
        playlist: PlaylistEntity,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean
    ) = delegate.writePlaylist(serverId, playlist, tracks, fetchedAt, fresh)

    // Protected primitives are only reached through the delegate's own queries and transactions.
    override fun observeTables(query: SupportSQLiteQuery): Flow<Int> = error(UNUSED)

    override suspend fun isFetched(serverId: String, key: String): Boolean = error(UNUSED)

    override suspend fun album(serverId: String, id: String): AlbumEntity? = error(UNUSED)

    override suspend fun artist(serverId: String, id: String): ArtistEntity? = error(UNUSED)

    override suspend fun playlist(serverId: String, id: String): PlaylistEntity? = error(UNUSED)

    override suspend fun albumArtistsOf(serverId: String, albumId: String): List<AlbumArtistEntity> = error(UNUSED)

    override suspend fun tracksOfAlbum(serverId: String, albumId: String): List<TrackEntity> = error(UNUSED)

    override suspend fun trackArtistsOfAlbum(serverId: String, albumId: String): List<TrackArtistEntity> = error(UNUSED)

    override suspend fun albumsOfArtist(serverId: String, key: String): List<AlbumEntity> = error(UNUSED)

    override suspend fun tracksOfPlaylist(serverId: String, playlistId: String): List<TrackEntity> = error(UNUSED)

    override suspend fun trackArtistsOfPlaylist(serverId: String, playlistId: String): List<TrackArtistEntity> =
        error(UNUSED)

    override suspend fun artistNamesOfAlbum(serverId: String, albumId: String): List<ArtistNameRow> = error(UNUSED)

    override suspend fun artistNamesOfPlaylist(serverId: String, playlistId: String): List<ArtistNameRow> =
        error(UNUSED)

    override suspend fun pendingKeys(serverId: String): List<OutboxKey> = error(UNUSED)

    override suspend fun upsertAlbums(albums: List<AlbumEntity>) = error(UNUSED)

    override suspend fun upsertArtists(artists: List<ArtistEntity>) = error(UNUSED)

    override suspend fun upsertTracks(tracks: List<TrackEntity>) = error(UNUSED)

    override suspend fun upsertPlaylist(playlist: PlaylistEntity) = error(UNUSED)

    override suspend fun upsertPlaylistEntries(entries: List<PlaylistTrackEntity>) = error(UNUSED)

    override suspend fun upsertEntries(entries: List<PageEntryEntity>) = error(UNUSED)

    override suspend fun upsertFetch(fetch: PageFetchEntity) = error(UNUSED)

    override suspend fun insertGenres(genres: List<GenreEntity>) = error(UNUSED)

    override suspend fun insertAlbumArtists(links: List<AlbumArtistEntity>) = error(UNUSED)

    override suspend fun insertAlbumGenres(links: List<AlbumGenreEntity>) = error(UNUSED)

    override suspend fun insertTrackArtists(links: List<TrackArtistEntity>) = error(UNUSED)

    override suspend fun insertTrackGenres(links: List<TrackGenreEntity>) = error(UNUSED)

    override suspend fun deleteAlbumArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteAlbumGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteTrackArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteTrackGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun storedTrackIds(serverId: String, albumId: String): List<String> = error(UNUSED)

    override suspend fun neededTrackIds(serverId: String, ids: List<String>): List<String> = error(UNUSED)

    override suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow> = error(UNUSED)

    override suspend fun detachTracks(serverId: String, ids: List<String>) = error(UNUSED)

    override suspend fun deleteTracks(serverId: String, ids: List<String>) = error(UNUSED)

    override suspend fun deleteEntriesOf(serverId: String, key: String) = error(UNUSED)

    override suspend fun deletePlaylistEntries(serverId: String, playlistId: String) = error(UNUSED)

    override suspend fun applyPendingTrackStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingAlbumStars(serverId: String) = error(UNUSED)

    override suspend fun applyPendingArtistStars(serverId: String) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
