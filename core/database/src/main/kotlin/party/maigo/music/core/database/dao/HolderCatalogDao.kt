package party.maigo.music.core.database.dao

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

/** [CatalogDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every CatalogDao method
@OptIn(ExperimentalCoroutinesApi::class)
class HolderCatalogDao(private val holder: MaigoDatabaseHolder) : CatalogDao() {
    private val delegate: CatalogDao get() = holder.database.catalogDao()

    override suspend fun upsertArtists(artists: List<ArtistEntity>) = delegate.upsertArtists(artists)

    override suspend fun upsertAlbums(albums: List<AlbumEntity>) = delegate.upsertAlbums(albums)

    override suspend fun upsertTracks(tracks: List<TrackEntity>) = delegate.upsertTracks(tracks)

    override suspend fun upsertGenres(genres: List<GenreEntity>) = delegate.upsertGenres(genres)

    override suspend fun replaceTrackLinks(
        serverId: String,
        ownerIds: List<String>,
        artists: List<TrackArtistEntity>,
        genres: List<TrackGenreEntity>
    ) = delegate.replaceTrackLinks(serverId, ownerIds, artists, genres)

    override suspend fun replaceAlbumLinks(
        serverId: String,
        ownerIds: List<String>,
        artists: List<AlbumArtistEntity>,
        genres: List<AlbumGenreEntity>
    ) = delegate.replaceAlbumLinks(serverId, ownerIds, artists, genres)

    override suspend fun sweep(serverId: String, generation: Long) = delegate.sweep(serverId, generation)

    override fun observeCountRows(serverId: String): Flow<CatalogCountsRow> =
        holder.generation.flatMapLatest { holder.database.catalogDao().observeCountRows(serverId) }

    override suspend fun getArtists(serverId: String) = delegate.getArtists(serverId)

    override suspend fun getAlbums(serverId: String) = delegate.getAlbums(serverId)

    override suspend fun getTracks(serverId: String) = delegate.getTracks(serverId)

    override suspend fun getGenres(serverId: String) = delegate.getGenres(serverId)

    override suspend fun getTrackArtists(serverId: String) = delegate.getTrackArtists(serverId)

    override suspend fun getAlbumArtists(serverId: String) = delegate.getAlbumArtists(serverId)

    override suspend fun getTrackGenres(serverId: String) = delegate.getTrackGenres(serverId)

    override suspend fun getAlbumGenres(serverId: String) = delegate.getAlbumGenres(serverId)

    // Protected primitives are only reached through the delegate's own transactions.
    override suspend fun insertTrackArtists(rows: List<TrackArtistEntity>) = error(UNUSED)

    override suspend fun insertAlbumArtists(rows: List<AlbumArtistEntity>) = error(UNUSED)

    override suspend fun insertTrackGenres(rows: List<TrackGenreEntity>) = error(UNUSED)

    override suspend fun insertAlbumGenres(rows: List<AlbumGenreEntity>) = error(UNUSED)

    override suspend fun deleteTrackArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteTrackGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteAlbumArtistsOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteAlbumGenresOf(serverId: String, ownerIds: List<String>) = error(UNUSED)

    override suspend fun deleteStaleTrackArtists(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleTrackGenres(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleAlbumArtists(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleAlbumGenres(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleTracks(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleAlbums(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleArtists(serverId: String, generation: Long) = error(UNUSED)

    override suspend fun deleteStaleGenres(serverId: String, generation: Long) = error(UNUSED)

    private companion object {
        const val UNUSED = "Internal DAO primitive, not reachable through the holder"
    }
}
