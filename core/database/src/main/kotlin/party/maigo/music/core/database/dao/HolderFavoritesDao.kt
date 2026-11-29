package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.observe

/** [FavoritesDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
@Suppress("TooManyFunctions") // mirrors every FavoritesDao method
class HolderFavoritesDao(private val holder: MaigoDatabaseHolder) : FavoritesDao() {
    private val delegate: FavoritesDao get() = holder.database.favoritesDao()

    override fun observeTracks(serverId: String, byName: Boolean): Flow<List<FavoriteTrackRow>> =
        holder.observe { it.favoritesDao().observeTracks(serverId, byName) }

    override fun observeAlbums(serverId: String, byName: Boolean): Flow<List<FavoriteAlbumRow>> =
        holder.observe { it.favoritesDao().observeAlbums(serverId, byName) }

    override fun observeArtists(serverId: String, byName: Boolean): Flow<List<FavoriteArtistRow>> =
        holder.observe { it.favoritesDao().observeArtists(serverId, byName) }

    override fun observeTotals(serverId: String, kind: String): Flow<FavoritesTotals> =
        holder.observe { it.favoritesDao().observeTotals(serverId, kind) }

    override fun observeState(serverId: String, kind: String, id: String): Flow<StarStateRow> =
        holder.observe { it.favoritesDao().observeState(serverId, kind, id) }

    override fun observeFetched(serverId: String): Flow<Boolean> =
        holder.observe { it.favoritesDao().observeFetched(serverId) }

    @Suppress("LongParameterList") // mirrors FavoritesDao.writeStarred
    override suspend fun writeStarred(
        serverId: String,
        artists: List<ArtistEntity>,
        albums: List<AlbumWrite>,
        tracks: List<TrackWrite>,
        fetchedAt: Long,
        fresh: Boolean
    ) = delegate.writeStarred(serverId, artists, albums, tracks, fetchedAt, fresh)

    // Protected primitives are only reached through the delegate's own queries and transactions.
    override fun tracksByDate(serverId: String): Flow<List<FavoriteTrackRaw>> = error(UNUSED)

    override fun tracksByName(serverId: String): Flow<List<FavoriteTrackRaw>> = error(UNUSED)

    override fun trackLinks(serverId: String): Flow<List<LinkedArtistRow>> = error(UNUSED)

    override fun albumLinksOfTracks(serverId: String): Flow<List<LinkedArtistRow>> = error(UNUSED)

    override fun fetchStamped(serverId: String): Flow<Boolean> = error(UNUSED)

    override fun albumsByDate(serverId: String): Flow<List<FavoriteAlbumRow>> = error(UNUSED)

    override fun albumsByName(serverId: String): Flow<List<FavoriteAlbumRow>> = error(UNUSED)

    override fun artistsByDate(serverId: String): Flow<List<FavoriteArtistRow>> = error(UNUSED)

    override fun artistsByName(serverId: String): Flow<List<FavoriteArtistRow>> = error(UNUSED)

    override fun trackTotals(serverId: String): Flow<FavoritesTotals> = error(UNUSED)

    override fun albumTotals(serverId: String): Flow<FavoritesTotals> = error(UNUSED)

    override fun artistTotals(serverId: String): Flow<FavoritesTotals> = error(UNUSED)

    override fun trackState(serverId: String, id: String): Flow<StarStateRow> = error(UNUSED)

    override fun albumState(serverId: String, id: String): Flow<StarStateRow> = error(UNUSED)

    override fun artistState(serverId: String, id: String): Flow<StarStateRow> = error(UNUSED)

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

    override suspend fun knownAlbums(serverId: String, ids: List<String>): List<TrackAlbumRow> = error(UNUSED)

    override suspend fun upsertFetch(fetch: PageFetchEntity) = error(UNUSED)

    override suspend fun deleteFetch(serverId: String, key: String) = error(UNUSED)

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
