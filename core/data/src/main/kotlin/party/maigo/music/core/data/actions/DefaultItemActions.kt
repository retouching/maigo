package party.maigo.music.core.data.actions

import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.favorites.FavoritesRepository
import party.maigo.music.core.data.pins.PinsRepository
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.library.PinKind

class DefaultItemActions @Inject constructor(
    private val favorites: FavoritesRepository,
    private val pins: PinsRepository
) : ItemActions {
    override suspend fun toggleFavorite(serverId: String, target: MenuTarget): AppResult<Unit> {
        val kind = target.favoriteKind() ?: return AppResult.Success(Unit)
        return favorites.toggle(serverId, kind, target.id)
    }

    override suspend fun togglePin(serverId: String, target: MenuTarget): AppResult<Unit> = when (target) {
        is MenuTarget.Track -> AppResult.Success(Unit)
        is MenuTarget.Album ->
            pins.toggle(serverId, PinKind.Album, target.id, target.name, target.artist, target.cover?.coverArtId)
        is MenuTarget.Artist ->
            pins.toggle(serverId, PinKind.Artist, target.id, target.name, null, target.cover?.coverArtId)
        is MenuTarget.Playlist ->
            pins.toggle(serverId, PinKind.Playlist, target.id, target.name, target.owner, target.cover?.coverArtId)
    }

    override fun observeMenuState(serverId: String, target: MenuTarget): Flow<MenuTarget> {
        val star = target.favoriteKind()?.let { favorites.observeState(serverId, it, target.id) }
            ?: flowOf(FavoriteState.NotStarred)
        val pinned = target.pinKind()?.let { pins.observeIsPinned(serverId, it, target.id) } ?: flowOf(false)
        return combine(star, pinned) { state, isPinned -> target.with(state, isPinned) }.distinctUntilChanged()
    }
}

private fun MenuTarget.favoriteKind(): FavoriteKind? = when (this) {
    is MenuTarget.Track -> FavoriteKind.Track
    is MenuTarget.Album -> FavoriteKind.Album
    is MenuTarget.Artist -> FavoriteKind.Artist
    is MenuTarget.Playlist -> null
}

private fun MenuTarget.pinKind(): PinKind? = when (this) {
    is MenuTarget.Track -> null
    is MenuTarget.Album -> PinKind.Album
    is MenuTarget.Artist -> PinKind.Artist
    is MenuTarget.Playlist -> PinKind.Playlist
}

private fun MenuTarget.with(state: FavoriteState, isPinned: Boolean): MenuTarget = when (this) {
    is MenuTarget.Track -> copy(favorite = state.starred, favoritePending = state.pending)
    is MenuTarget.Album -> copy(favorite = state.starred, favoritePending = state.pending, pinned = isPinned)
    is MenuTarget.Artist -> copy(favorite = state.starred, favoritePending = state.pending, pinned = isPinned)
    is MenuTarget.Playlist -> copy(pinned = isPinned)
}
