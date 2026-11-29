package party.maigo.music.feature.favorites.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.favorites.FavoritesRepository
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary

/** A refresh as the view model asked for it. */
data class RefreshCall(val serverId: String, val force: Boolean)

/**
 * The cached favorites the test sets (latest first); the A-Z order sorts by name. Refreshes answer [results] in
 * turn, and wait for [gate] when it is set.
 */
class FakeFavoritesRepository : FavoritesRepository {
    val tracks = MutableStateFlow<List<FavoriteTrack>>(emptyList())
    val albums = MutableStateFlow<List<FavoriteAlbum>>(emptyList())
    val artists = MutableStateFlow<List<FavoriteArtist>>(emptyList())
    val observed = CopyOnWriteArrayList<Pair<String, FavoritesSort>>()
    val calls = CopyOnWriteArrayList<RefreshCall>()

    /** What the next refreshes answer. Each call takes the first entry, the last one repeats. */
    var results: MutableList<AppResult<Unit>> = mutableListOf(AppResult.Success(Unit))

    /** Whether the favorites page has a stamp, from an earlier session. */
    val fetched = MutableStateFlow(false)

    /** When set, `refresh` suspends until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    override fun observeTracks(serverId: String, sort: FavoritesSort): Flow<List<FavoriteTrack>> {
        observed += serverId to sort
        return tracks.map { list -> if (sort == FavoritesSort.AToZ) list.sortedBy { it.title.lowercase() } else list }
    }

    override fun observeAlbums(serverId: String, sort: FavoritesSort): Flow<List<FavoriteAlbum>> {
        observed += serverId to sort
        return albums.map { list -> if (sort == FavoritesSort.AToZ) list.sortedBy { it.name.lowercase() } else list }
    }

    override fun observeArtists(serverId: String, sort: FavoritesSort): Flow<List<FavoriteArtist>> {
        observed += serverId to sort
        return artists.map { list -> if (sort == FavoritesSort.AToZ) list.sortedBy { it.name.lowercase() } else list }
    }

    override fun observeSummary(serverId: String, kind: FavoriteKind): Flow<FavoritesSummary> = when (kind) {
        FavoriteKind.Track -> tracks.map { list -> FavoritesSummary(list.size, list.sumOf { it.durationMs }) }
        FavoriteKind.Album -> albums.map { list -> FavoritesSummary(list.size, list.size * ALBUM_MILLIS) }
        FavoriteKind.Artist -> artists.map { list -> FavoritesSummary(list.size, 0L) }
    }

    override fun observeFetched(serverId: String): Flow<Boolean> = fetched

    override fun observeState(serverId: String, kind: FavoriteKind, id: String): Flow<FavoriteState> =
        MutableStateFlow(FavoriteState.NotStarred)

    override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> {
        calls += RefreshCall(serverId, force)
        gate?.await()
        return if (results.size > 1) results.removeAt(0) else results.first()
    }

    override suspend fun toggle(serverId: String, kind: FavoriteKind, id: String): AppResult<Unit> =
        AppResult.Success(Unit)

    private companion object {
        const val ALBUM_MILLIS = 1_800_000L
    }
}
