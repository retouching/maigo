package party.maigo.music.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.designsystem.component.MaigoBottomBar
import party.maigo.music.core.designsystem.component.MaigoBottomBarItem
import party.maigo.music.feature.server.navigation.AddServerDestination
import party.maigo.music.feature.settings.navigation.SettingsSearchDestination

/**
 * The navigation host over the bottom bar. The bar shows the tab of the current entry's graph, on the tab roots, the
 * detail pages and the settings; it is hidden on the add-server screen and the settings search (a full-screen
 * search with its keyboard). Screens never go under the bar: the host takes the height left above it. The bar pads
 * itself for the system navigation bar; without the bar, the host pads for the navigation bar and the keyboard, so
 * the settings search results end above the keyboard (the add-server form's own `imePadding` then adds nothing).
 * Pages and tabs change with no animation (owner, 2026-11-29): no fade, no slide, and the system back gesture
 * shows no preview of the page below.
 *
 * Tests give their own [sessionEvents], [navController] and stand-in [screens].
 */
private val HIDDEN_BAR_INSETS: WindowInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets.ime)

@Composable
internal fun MaigoShell(
    startAtHome: Boolean,
    sessionEvents: Flow<SessionEvent>,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    screens: ShellScreens = FeatureScreens
) {
    val startAtHomeOnce = rememberSaveable { startAtHome }
    val navigator = remember(navController) { ShellNavigator(navController) }
    LaunchedEffect(navigator, sessionEvents) {
        sessionEvents.collect { event -> navigator.sessionEnded(event) }
    }
    val graph: NavGraphBuilder.() -> Unit = remember(navController, navigator, screens) {
        { maigoGraph(navController, navigator, screens) }
    }
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    // Before the host sets its graph there is no entry yet: a start on the home shows its bar from the first frame.
    val tab = if (destination == null) {
        TopLevelTab.Home.takeIf { startAtHomeOnce }
    } else {
        TopLevelTab.of(destination)?.takeUnless { destination.hidesBar() }
    }
    val barShown = tab != null
    Column(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = if (startAtHomeOnce) HomeGraph else AddServerDestination(),
            modifier = Modifier
                .weight(1f)
                .then(if (barShown) Modifier else Modifier.windowInsetsPadding(HIDDEN_BAR_INSETS))
                .testTag(ShellTags.CONTENT),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None },
            builder = graph
        )
        if (tab != null) ShellBottomBar(current = tab, navigator = navigator)
    }
}

private fun NavDestination.hidesBar(): Boolean =
    hasRoute<AddServerDestination>() || hasRoute<SettingsSearchDestination>()

@Composable
private fun ShellBottomBar(current: TopLevelTab, navigator: ShellNavigator) {
    val labels = TopLevelTab.entries.map { stringResource(it.label) }
    val items = remember(current, labels, navigator) {
        TopLevelTab.entries.mapIndexed { index, tab ->
            MaigoBottomBarItem(
                label = labels[index],
                icon = tab.icon,
                selected = tab == current,
                onClick = { navigator.openTab(tab) }
            )
        }.toImmutableList()
    }
    MaigoBottomBar(items = items, modifier = Modifier.testTag(ShellTags.BOTTOM_BAR))
}
