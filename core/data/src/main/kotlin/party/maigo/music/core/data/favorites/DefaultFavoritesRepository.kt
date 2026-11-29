package party.maigo.music.core.data.favorites

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.map
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.refresh.Fetched
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.search.toWrite
import party.maigo.music.core.database.dao.FavoritesDao
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

class DefaultFavoritesRepository
@Suppress("LongParameterList")
@Inject
constructor(
    private val dao: FavoritesDao,
    private val outbox: OutboxDao,
    private val provider: MusicProvider,
    private val refresher: PageRefresher,
    private val flusher: OutboxFlusher,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : FavoritesRepository {
    private val mapper = CatalogMapper(clock)

    override fun observeTracks(serverId: String, sort: FavoritesSort): Flow<List<FavoriteTrack>> =
        dao.observeTracks(serverId, sort.byName())
            .map { rows -> rows.map { it.toModel(serverId) } }
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    override fun observeAlbums(serverId: String, sort: FavoritesSort): Flow<List<FavoriteAlbum>> =
        dao.observeAlbums(serverId, sort.byName())
            .map { rows -> rows.map { it.toModel(serverId) } }
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    override fun observeArtists(serverId: String, sort: FavoritesSort): Flow<List<FavoriteArtist>> =
        dao.observeArtists(serverId, sort.byName())
            .map { rows -> rows.map { it.toModel(serverId) } }
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    override fun observeSummary(serverId: String, kind: FavoriteKind): Flow<FavoritesSummary> =
        dao.observeTotals(serverId, kind.stored())
            .map { FavoritesSummary(it.count, it.durationMs) }
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    override fun observeState(serverId: String, kind: FavoriteKind, id: String): Flow<FavoriteState> =
        dao.observeState(serverId, kind.stored(), id)
            .map { FavoriteState(it.starred, it.pending) }
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    /** What `getStarred2` answered, and the flusher's [OutboxFlusher.settled] count read before the call. */
    private class StarredFetch(val starred: Starred2Dto, val settledBefore: Long)

    override fun observeFetched(serverId: String): Flow<Boolean> =
        dao.observeFetched(serverId).distinctUntilChanged().flowOn(dispatchers.io)

    override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> = refresher.refresh(
        serverId = serverId,
        key = PageKey.FAVORITES,
        force = force,
        fetch = { credentials ->
            val settledBefore = flusher.settled()
            Fetched.of(provider.starred(credentials).map { StarredFetch(it, settledBefore) })
        },
        write = { fetched, now -> write(serverId, fetched, now) }
    )

    /**
     * One transaction that also stamps the page, so the next open within 15 minutes makes no call. When the flusher
     * settled a line during the call, the answer may predate a change the server took: it is written, but the page is
     * left stale so the next open fetches again.
     */
    private suspend fun write(serverId: String, fetched: StarredFetch, now: Long) {
        val albums = fetched.starred.album.map { mapper.album(serverId, it, now) }
        val tracks = fetched.starred.song.map { mapper.song(serverId, it, now) }
        dao.writeStarred(
            serverId = serverId,
            artists = fetched.starred.artist.map { mapper.artist(serverId, it, now) },
            albums = albums.map { it.toWrite() },
            tracks = tracks.map { it.toWrite() },
            fetchedAt = now,
            fresh = flusher.settled() == fetched.settledBefore
        )
    }

    override suspend fun toggle(serverId: String, kind: FavoriteKind, id: String): AppResult<Unit> {
        val stored = try {
            withContext(dispatchers.io) { outbox.toggle(serverId, kind.stored(), id, clock.nowEpochMillis()) }
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            AppResult.Failure(e.toStorageError())
        }
        if (stored is AppResult.Success) flusher.requestFlush()
        return stored
    }
}
