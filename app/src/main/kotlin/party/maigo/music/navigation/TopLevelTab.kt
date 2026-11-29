package party.maigo.music.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable
import party.maigo.music.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.feature.favorites.navigation.FavoritesDestination
import party.maigo.music.feature.home.navigation.HomeDestination
import party.maigo.music.feature.library.navigation.LibraryDestination
import party.maigo.music.feature.search.navigation.SearchDestination

/** The nested graph of the home tab: the home, the pages it opens and the settings. */
@Serializable
data object HomeGraph

/** The nested graph of the search tab. */
@Serializable
data object SearchGraph

/** The nested graph of the library tab. */
@Serializable
data object LibraryGraph

/** The nested graph of the favorites tab. */
@Serializable
data object FavoritesGraph

/**
 * The four tabs of the bottom bar, in bar order. Each one is a nested graph ([graph], route [graphRoute]) whose start
 * destination is the tab's own screen ([root]); the album, artist and playlist pages are declared in every graph, so
 * a page opens in the tab it was opened from and stays in its stack.
 */
internal enum class TopLevelTab(
    val graph: Any,
    val graphRoute: KClass<*>,
    val root: KClass<*>,
    @param:StringRes val label: Int
) {
    Home(HomeGraph, HomeGraph::class, HomeDestination::class, R.string.tab_home),
    Search(SearchGraph, SearchGraph::class, SearchDestination::class, R.string.tab_search),
    Library(LibraryGraph, LibraryGraph::class, LibraryDestination::class, R.string.tab_library),
    Favorites(FavoritesGraph, FavoritesGraph::class, FavoritesDestination::class, R.string.tab_favorites);

    val icon: ImageVector
        get() = when (this) {
            Home -> MaigoIcons.House
            Search -> MaigoIcons.Search
            Library -> MaigoIcons.Library
            Favorites -> MaigoIcons.Heart
        }

    companion object {
        /** The tab whose graph holds [destination], or null outside the tabs (the add-server screen). */
        fun of(destination: NavDestination?): TopLevelTab? = destination?.hierarchy?.firstNotNullOfOrNull { node ->
            entries.firstOrNull { node.hasRoute(it.graphRoute) }
        }
    }
}
