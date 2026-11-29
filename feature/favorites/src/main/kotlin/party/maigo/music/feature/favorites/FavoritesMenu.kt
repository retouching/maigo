package party.maigo.music.feature.favorites

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.model.library.MenuTarget

/**
 * The « … » menu of a favorite. The open menu follows its item through [ItemActions.observeMenuState], so its star
 * and pin entries change in place; a server change closes it. A refused change leaves everything as it is.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FavoritesMenu(
    private val scope: CoroutineScope,
    private val serverId: StateFlow<String?>,
    private val itemActions: ItemActions
) {
    private val open = MutableStateFlow<FavoritesMenuUi?>(null)

    val menu: Flow<FavoritesMenuUi?> = combine(serverId, open) { id, shown -> id to shown }
        .flatMapLatest { (id, shown) ->
            if (id == null || shown == null) {
                flowOf(null)
            } else {
                itemActions.observeMenuState(id, shown.target).map { shown.copy(target = it) }
            }
        }

    init {
        scope.launch { serverId.collect { open.value = null } }
    }

    fun open(menu: FavoritesMenuUi) {
        open.value = menu
    }

    fun close() {
        open.value = null
    }

    fun toggleFavorite(target: MenuTarget?) = run(target) { id, item -> itemActions.toggleFavorite(id, item) }

    fun togglePin(target: MenuTarget?) = run(target) { id, item -> itemActions.togglePin(id, item) }

    private fun run(target: MenuTarget?, change: suspend (String, MenuTarget) -> AppResult<Unit>) {
        val id = serverId.value ?: return
        val item = target ?: return
        scope.launch { change(id, item) }
    }
}
