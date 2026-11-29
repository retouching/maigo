package party.maigo.music.core.data.actions

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.library.MenuTarget

/**
 * What the "..." menus do, shared by every screen that opens one. A target that cannot take an action (a playlist
 * has no star, a track has no pin) answers success and changes nothing.
 */
interface ItemActions {
    /** Flips the star of [target] (see `FavoritesRepository.toggle`). */
    suspend fun toggleFavorite(serverId: String, target: MenuTarget): AppResult<Unit>

    /** Pins [target], or unpins it, keeping a copy of its name, subtitle and cover. */
    suspend fun togglePin(serverId: String, target: MenuTarget): AppResult<Unit>

    /**
     * [target] with its star, the pending flag of the star and its pin kept up to date, for the menu while it is
     * open. The other fields stay as given.
     */
    fun observeMenuState(serverId: String, target: MenuTarget): Flow<MenuTarget>
}
