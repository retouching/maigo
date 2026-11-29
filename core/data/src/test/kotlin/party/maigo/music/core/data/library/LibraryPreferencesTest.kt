package party.maigo.music.core.data.library

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.model.library.LibraryViewMode

@RunWith(RobolectricTestRunner::class)
class LibraryPreferencesTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val file = File(context.filesDir, "library-prefs-${UUID.randomUUID()}.preferences_pb")

    @After
    fun tearDown() {
        file.delete()
    }

    private fun TestScope.store() = libraryPrefsDataStore(backgroundScope) { file }

    @Test
    fun `nothing saved gives the grid, A to Z everywhere and the latest favorites first`() = runTest {
        val settings = DataStoreLibraryPreferences(store()).settings.first()

        assertEquals(LibrarySettings(), settings)
        assertEquals(LibraryViewMode.Grid, settings.albumViewMode)
        LibraryTab.entries.forEach { assertEquals(LibrarySort.AToZ, settings.sortOf(it)) }
        assertEquals(FavoritesSort.RecentlyAdded, settings.favoritesSort)
    }

    @Test
    fun `the view mode, each tab's sort and the favorites sort are kept`() = runTest {
        val preferences = DataStoreLibraryPreferences(store())

        preferences.setAlbumViewMode(LibraryViewMode.List)
        preferences.setSort(LibraryTab.Albums, LibrarySort.Year)
        preferences.setSort(LibraryTab.Tracks, LibrarySort.RecentlyAdded)
        preferences.setFavoritesSort(FavoritesSort.AToZ)

        val settings = preferences.settings.first()
        assertEquals(LibraryViewMode.List, settings.albumViewMode)
        assertEquals(LibrarySort.Year, settings.sortOf(LibraryTab.Albums))
        assertEquals(LibrarySort.RecentlyAdded, settings.sortOf(LibraryTab.Tracks))
        assertEquals(LibrarySort.AToZ, settings.sortOf(LibraryTab.Artists))
        assertEquals(FavoritesSort.AToZ, settings.favoritesSort)
    }

    @Test
    fun `a sort a tab does not offer is not kept`() = runTest {
        val preferences = DataStoreLibraryPreferences(store())

        preferences.setSort(LibraryTab.Artists, LibrarySort.Year)

        assertEquals(LibrarySort.AToZ, preferences.settings.first().sortOf(LibraryTab.Artists))
    }

    @Test
    fun `a corrupted file reads as the defaults and the next choice is saved`() = runTest {
        file.writeBytes(byteArrayOf(0x7f, 0x01, 0x02, 0x03, 0x04))
        val preferences = DataStoreLibraryPreferences(store())

        assertEquals(LibrarySettings(), preferences.settings.first())
        preferences.setSort(LibraryTab.Albums, LibrarySort.Year)

        assertEquals(LibrarySort.Year, preferences.settings.first().sortOf(LibraryTab.Albums))
    }

    @Test
    fun `an unknown stored value reads as the default`() = runTest {
        val store = store()
        store.edit {
            it[stringPreferencesKey("album_view_mode")] = "Carousel"
            it[stringPreferencesKey("sort_Albums")] = "Rating"
            it[stringPreferencesKey("favorites_sort")] = "Shuffle"
        }

        assertEquals(LibrarySettings(), DataStoreLibraryPreferences(store).settings.first())
    }

    @Test
    fun `clearing goes back to the defaults`() = runTest {
        val preferences = DataStoreLibraryPreferences(store())
        preferences.setAlbumViewMode(LibraryViewMode.List)
        preferences.setSort(LibraryTab.Albums, LibrarySort.Year)

        preferences.settings.test {
            assertEquals(LibraryViewMode.List, awaitItem().albumViewMode)
            preferences.clear()
            assertEquals(LibrarySettings(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
