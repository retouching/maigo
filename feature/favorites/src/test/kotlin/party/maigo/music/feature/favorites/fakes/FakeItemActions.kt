package party.maigo.music.feature.favorites.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.model.library.MenuTarget

/** A menu state the test drives: stars and pins flip the stored flags, the way the repository does. */
class FakeItemActions : ItemActions {
    val favorites = CopyOnWriteArrayList<Pair<String, MenuTarget>>()
    val pins = CopyOnWriteArrayList<Pair<String, MenuTarget>>()
    val observed = CopyOnWriteArrayList<Pair<String, MenuTarget>>()
    private val flags = MutableStateFlow(Pair(false, false))

    /** Runs on each star toggle, to simulate the row and the `outbox` line being written. */
    var onToggleFavorite: (MenuTarget) -> Unit = {}

    override suspend fun toggleFavorite(serverId: String, target: MenuTarget): AppResult<Unit> {
        favorites += serverId to target
        flags.value = flags.value.copy(first = !flags.value.first)
        onToggleFavorite(target)
        return AppResult.Success(Unit)
    }

    override suspend fun togglePin(serverId: String, target: MenuTarget): AppResult<Unit> {
        pins += serverId to target
        flags.value = flags.value.copy(second = !flags.value.second)
        return AppResult.Success(Unit)
    }

    override fun observeMenuState(serverId: String, target: MenuTarget): Flow<MenuTarget> {
        observed += serverId to target
        return flags.map { (favorite, pinned) ->
            when (target) {
                is MenuTarget.Album -> target.copy(favorite = favorite, pinned = pinned)
                is MenuTarget.Artist -> target.copy(favorite = favorite, pinned = pinned)
                is MenuTarget.Playlist -> target.copy(pinned = pinned)
                is MenuTarget.Track -> target.copy(favorite = favorite)
            }
        }
    }
}
