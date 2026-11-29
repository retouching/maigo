package party.maigo.music.feature.home

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.model.library.MenuTarget

/** What the home screen asks of its view model. */
sealed interface HomeAction {
    /** The screen starts, first time or back from the background: a silent refresh, free when the cache is fresh. */
    data object Opened : HomeAction

    /** Pull to refresh: always asks the server. */
    data object Refresh : HomeAction

    /** « Réessayer » on the error notification or on the offline empty state: always asks the server. */
    data object Retry : HomeAction

    /** The cross of the error notification, or its own closing after six seconds. */
    data object DismissError : HomeAction

    /** A chip of the filter row. */
    data class SelectFilter(val filter: HomeFilter) : HomeAction

    /**
     * A long press on an album, an artist, a playlist or a quick pick: opens its menu. A track brings the
     * [subtitle] and the [artists] its menu header and « Go to artist » entries use.
     */
    data class OpenMenu(
        val target: MenuTarget,
        val subtitle: String = "",
        val artists: ImmutableList<MaigoMenuArtist> = persistentListOf()
    ) : HomeAction

    data object CloseMenu : HomeAction

    /** The star entry of the open menu. */
    data object ToggleFavorite : HomeAction

    /** The pin entry of the open menu. */
    data object TogglePin : HomeAction
}
