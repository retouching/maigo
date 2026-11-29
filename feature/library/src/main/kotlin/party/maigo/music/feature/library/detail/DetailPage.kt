package party.maigo.music.feature.library.detail

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.refresh.PageRefreshRunner
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState

/**
 * One detail page of the current server: its cached value through [observe] (null while the page was never
 * fetched) and its refreshes through [refresh], with the shared triggers of [PageRefreshRunner] (start of the
 * screen, return of the network, pull, retry). The work runs in [scope], the view model's: a server change drops the
 * refreshes of the previous one and reads the page again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DetailPage<T : Any>(
    scope: CoroutineScope,
    servers: ServerRepository,
    connectivity: ConnectivityStatus,
    private val observe: (serverId: String) -> Flow<T?>,
    refresh: suspend (serverId: String, force: Boolean) -> AppResult<Unit>
) {
    private val runner = PageRefreshRunner(connectivity, refresh)
    private val current = MutableStateFlow<String?>(null)

    /** The current server, null while there is none. */
    val serverId: StateFlow<String?> = current.asStateFlow()

    private val cached: Flow<Cached<T>?> = current.flatMapLatest { id ->
        flow {
            emit(null)
            if (id != null) emitAll(observe(id).map { Cached(it) })
        }
    }

    val state: Flow<DetailPageState<T>> =
        combine(cached, runner.session, connectivity.state, ::detailPageStateOf)

    init {
        scope.launch {
            servers.observeCurrentServer()
                .map { (it as? ServerState.Present)?.server?.id }
                .distinctUntilChanged()
                .collect { id -> current.value = id }
        }
        scope.launch {
            current.collectLatest { id ->
                runner.reset()
                if (id != null) runner.serve(id)
            }
        }
    }

    fun onAction(action: DetailPageAction) = when (action) {
        DetailPageAction.Opened -> runner.opened()
        DetailPageAction.Refresh -> runner.pull()
        DetailPageAction.Retry -> runner.retry()
        DetailPageAction.DismissError -> runner.dismissError()
    }
}
