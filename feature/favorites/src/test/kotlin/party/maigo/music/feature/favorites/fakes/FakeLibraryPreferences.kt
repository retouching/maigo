package party.maigo.music.feature.favorites.fakes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.library.LibrarySettings
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode

/** The display choices in memory, kept the way the DataStore keeps them (a sort the tab lacks is not kept). */
class FakeLibraryPreferences(initial: LibrarySettings = LibrarySettings()) : LibraryPreferences {
    override val settings = MutableStateFlow(initial)

    override suspend fun setAlbumViewMode(mode: LibraryViewMode) {
        settings.update { it.copy(albumViewMode = mode) }
    }

    override suspend fun setSort(tab: LibraryTab, sort: LibrarySort) {
        if (sort in tab.sorts) settings.update { it.copy(sorts = it.sorts + (tab to sort)) }
    }

    override suspend fun setFavoritesSort(sort: FavoritesSort) {
        settings.update { it.copy(favoritesSort = sort) }
    }

    override suspend fun clear() {
        settings.value = LibrarySettings()
    }
}
