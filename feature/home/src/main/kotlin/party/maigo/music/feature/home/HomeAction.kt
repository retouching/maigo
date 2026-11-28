package party.maigo.music.feature.home

/** What the home screen asks of its view model. */
sealed interface HomeAction {
    /** The screen starts, first time or back from the background: a silent refresh, free when the cache is fresh. */
    data object Opened : HomeAction

    /** Pull to refresh: always asks the server. */
    data object Refresh : HomeAction

    /** « Réessayer » on the error line or on the offline empty state: always asks the server. */
    data object Retry : HomeAction

    /** The cross of the error line. */
    data object DismissError : HomeAction
}
