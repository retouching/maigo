package party.maigo.music.core.data.favorites

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary

/**
 * The favorites of a server, read from the cache, and the star toggle. A toggle shows at once and waits in the
 * encrypted `outbox` until [OutboxFlusher] sends it; the lists and states already show the wanted state, with
 * `pending` set until the server took it.
 */
interface FavoritesRepository {
    fun observeTracks(serverId: String, sort: FavoritesSort): Flow<List<FavoriteTrack>>

    fun observeAlbums(serverId: String, sort: FavoritesSort): Flow<List<FavoriteAlbum>>

    fun observeArtists(serverId: String, sort: FavoritesSort): Flow<List<FavoriteArtist>>

    /** How many favorites of [kind] there are and their total length. */
    fun observeSummary(serverId: String, kind: FavoriteKind): Flow<FavoritesSummary>

    /** True while the favorites page has a stamp (fetched at least once): an empty list is then really empty. */
    fun observeFetched(serverId: String): Flow<Boolean>

    /** The star of one item, with its pending flag. */
    fun observeState(serverId: String, kind: FavoriteKind, id: String): Flow<FavoriteState>

    /**
     * Fetches every starred item (`getStarred2`) through the shared refresh rules, page `favorites`: fresh for
     * 15 minutes unless [force], `NetworkUnavailable` offline without a call, rejected credentials sign out. Pending
     * changes survive the write.
     */
    suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit>

    /**
     * Flips the star of one item: the row and the `outbox` line are written in one transaction, then the flusher is
     * asked to send. No confirmation and no wait for the server; a storage failure is the only error.
     */
    suspend fun toggle(serverId: String, kind: FavoriteKind, id: String): AppResult<Unit>
}
