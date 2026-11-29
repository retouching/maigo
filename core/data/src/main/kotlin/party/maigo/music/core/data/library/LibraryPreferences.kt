package party.maigo.music.core.data.library

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode

/** How the library and the favorites show: the album view, each tab's sort, and the favorites sort. */
data class LibrarySettings(
    val albumViewMode: LibraryViewMode = LibraryViewMode.Grid,
    val sorts: Map<LibraryTab, LibrarySort> = emptyMap(),
    val favoritesSort: FavoritesSort = FavoritesSort.Default
) {
    /** The sort of [tab]: the one kept when the tab offers it, else the default. */
    fun sortOf(tab: LibraryTab): LibrarySort = tab.supported(sorts[tab] ?: LibrarySort.Default)
}

/**
 * The library display choices, kept across launches (DataStore `library_prefs`, no personal data). Erased on a
 * sign-out (`ServerEraser`) and on a reset (`DefaultAppDataResetter`).
 */
interface LibraryPreferences {
    val settings: Flow<LibrarySettings>

    suspend fun setAlbumViewMode(mode: LibraryViewMode)

    /** Keeps [sort] for [tab]; a sort the tab does not offer is not kept. */
    suspend fun setSort(tab: LibraryTab, sort: LibrarySort)

    suspend fun setFavoritesSort(sort: FavoritesSort)

    /** Forgets every choice. */
    suspend fun clear()
}

/**
 * The DataStore of [LibraryPreferences] in [file]. A file that cannot be parsed is replaced by empty preferences, so
 * a corrupted file gives the defaults and the next choice is saved again instead of failing every write.
 */
fun libraryPrefsDataStore(scope: CoroutineScope, file: () -> File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file
    )

/** The DataStore of [LibraryPreferences]. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LibraryPrefsStore

/**
 * [LibraryPreferences] in a Preferences DataStore. Values are enum names; an unknown or unreadable one reads as the
 * default, and a store that cannot be read gives the defaults.
 */
class DataStoreLibraryPreferences @Inject constructor(@LibraryPrefsStore private val store: DataStore<Preferences>) :
    LibraryPreferences {
    override val settings: Flow<LibrarySettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { preferences ->
            LibrarySettings(
                albumViewMode = enumOf(preferences[VIEW_MODE], LibraryViewMode.Grid),
                sorts = LibraryTab.entries.mapNotNull { tab ->
                    LibrarySort.entries.firstOrNull { it.name == preferences[sortKey(tab)] }
                        ?.takeIf { it in tab.sorts }
                        ?.let { tab to it }
                }.toMap(),
                favoritesSort = enumOf(preferences[FAVORITES_SORT], FavoritesSort.Default)
            )
        }
        .distinctUntilChanged()

    override suspend fun setAlbumViewMode(mode: LibraryViewMode) {
        store.edit { it[VIEW_MODE] = mode.name }
    }

    override suspend fun setSort(tab: LibraryTab, sort: LibrarySort) {
        if (sort in tab.sorts) store.edit { it[sortKey(tab)] = sort.name }
    }

    override suspend fun setFavoritesSort(sort: FavoritesSort) {
        store.edit { it[FAVORITES_SORT] = sort.name }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    private companion object {
        val VIEW_MODE = stringPreferencesKey("album_view_mode")
        val FAVORITES_SORT = stringPreferencesKey("favorites_sort")

        fun sortKey(tab: LibraryTab) = stringPreferencesKey("sort_${tab.name}")

        inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
