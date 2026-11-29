package party.maigo.music.core.data.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.library.LibrarySettings
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode

/** In-memory [LibraryPreferences]; [clearFailure] makes [clear] throw it. */
class FakeLibraryPreferences : LibraryPreferences {
    val state = MutableStateFlow(LibrarySettings())

    var clears = 0
        private set

    var clearFailure: Exception? = null

    override val settings: Flow<LibrarySettings> = state

    override suspend fun setAlbumViewMode(mode: LibraryViewMode) {
        state.value = state.value.copy(albumViewMode = mode)
    }

    override suspend fun setSort(tab: LibraryTab, sort: LibrarySort) {
        state.value = state.value.copy(sorts = state.value.sorts + (tab to sort))
    }

    override suspend fun setFavoritesSort(sort: FavoritesSort) {
        state.value = state.value.copy(favoritesSort = sort)
    }

    override suspend fun clear() {
        clears++
        clearFailure?.let { throw it }
        state.value = LibrarySettings()
    }
}
