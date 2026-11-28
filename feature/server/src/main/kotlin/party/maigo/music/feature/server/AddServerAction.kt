package party.maigo.music.feature.server

sealed interface AddServerAction {
    /** « Connect » on step 1. Asks for confirmation first when the address is `http://`. */
    data object Connect : AddServerAction

    data object ConfirmCleartext : AddServerAction

    data object DismissCleartext : AddServerAction

    /** « Save » on step 2. */
    data object Save : AddServerAction

    /** Back from step 2 to step 1, nothing stored. */
    data object Back : AddServerAction

    /** The navigation event for `saved` was handled. */
    data object SavedConsumed : AddServerAction

    /** The `connected` event was handled. */
    data object ConnectedConsumed : AddServerAction
}
