package party.maigo.music.feature.library.tab

import androidx.paging.CombinedLoadStates
import androidx.paging.LoadState
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.library.LibraryLoadException
import party.maigo.music.core.data.refresh.RefreshFailureKind
import party.maigo.music.core.model.DomainError

/** What the list part of the library shows under the chips. */
internal enum class LibraryBody {
    /** The server answered that it has no album (« Empty library »): no pins, no toolbar. */
    EmptyLibrary,

    /** Nothing to show yet and the first rows are on their way: skeletons, the toolbar stays usable. */
    Loading,

    /** The rows. */
    Items,

    /** Filters on and the list reached its end empty: « No results » and « Clear filters ». */
    NoResults,

    /** Nothing saved for this list and no connection (« No connection »). */
    NoConnectionEmpty,

    /** Nothing saved for this list and the server does not answer. */
    ServerUnreachableEmpty,

    /** Nothing saved for this list and the server failed otherwise. */
    LoadFailed,

    /** Online, unfiltered, the source loaded to its end and empty (no playlist on the server): « No playlists ». */
    EmptyTab,

    /** An unfiltered empty list not known complete (offline partly loaded, unreachable): only the toolbar. */
    EmptyList
}

/** The error of the list's last failed load, refresh first. */
internal fun CombinedLoadStates.failure(): Throwable? =
    (refresh as? LoadState.Error)?.error ?: (append as? LoadState.Error)?.error

/**
 * The body from the list and its loads. Rows win over everything but an empty library; an empty list shows the
 * failure of its load when there is one, the skeletons while it loads, then « No results » when filtered.
 */
internal fun libraryBodyOf(state: LibraryUiState, itemCount: Int, loads: CombinedLoadStates): LibraryBody {
    val failure = loads.failure()
    val loading = loads.refresh is LoadState.Loading || loads.append is LoadState.Loading
    return when {
        state.emptyLibrary -> LibraryBody.EmptyLibrary
        itemCount > 0 -> LibraryBody.Items
        failure != null -> failureBody(failure, state.connection)
        loading || !state.list.ready || state.list.loadingBar -> LibraryBody.Loading
        state.filters.isActive -> LibraryBody.NoResults
        state.connection == ConnectivityState.NoConnection -> LibraryBody.NoConnectionEmpty
        state.connection == ConnectivityState.Online && state.list.complete -> LibraryBody.EmptyTab
        else -> LibraryBody.EmptyList
    }
}

private fun failureBody(failure: Throwable, connection: ConnectivityState): LibraryBody =
    when (RefreshFailureKind.of(failure.domainError(), connection)) {
        RefreshFailureKind.NoConnection -> LibraryBody.NoConnectionEmpty
        RefreshFailureKind.ServerUnreachable -> LibraryBody.ServerUnreachableEmpty
        RefreshFailureKind.LoadFailed -> LibraryBody.LoadFailed
    }

private fun Throwable.domainError(): DomainError = (this as? LibraryLoadException)?.error ?: DomainError.ServerError()
