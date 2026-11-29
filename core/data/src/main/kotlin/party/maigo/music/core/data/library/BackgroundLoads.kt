package party.maigo.music.core.data.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.model.DomainError

/**
 * The background loading of the library lists that the server does not sort, and why it stopped. Failures and
 * « Retry » requests are kept in memory by list key (the keys hold genre names: never log them).
 */
internal class BackgroundLoads(
    private val status: ConnectivityStatus,
    private val connectivity: ConnectivityMonitor,
    private val pages: PageDao,
    private val clock: Clock
) {
    private val failures = MutableStateFlow<Map<String, DomainError>>(emptyMap())
    private val resumes = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Why the background loading of [key] stopped, null while it loads or once it ended. */
    fun failure(key: String): Flow<DomainError?> = failures.map { it[key] }.distinctUntilChanged()

    /** « Retry », or a refresh that worked: the loading of [key] starts again (nothing when it is not collected). */
    fun resume(key: String) {
        resumes.update { it + (key to (it[key] ?: 0) + 1) }
    }

    /**
     * The loader of one list ([key]): a refresh that works (pull, retry of a failed page) starts its background
     * loading again, so a failure it kept is cleared and the rest of the list loads.
     */
    fun listLoader(serverId: String, key: String, parts: List<SourcePart>, loader: LibraryPageLoader) =
        LibraryListLoader(
            serverId = serverId,
            parts = parts,
            loader = loader,
            pages = pages,
            connectivity = connectivity,
            clock = clock,
            onRefreshed = { resume(key) }
        )

    /**
     * Loads the rest of an incomplete source while the list is collected: the first load if the pager has not run it,
     * then part after part, again each time the connection changes or [resume] asks for it. A failure stops it and is
     * kept (the list state shows it: no bar, the notification) until the next load starts, online; it stops for good
     * at the end (the list then takes its sort). After a failed first load it waits for one of those reasons instead
     * of asking again at once, then refreshes the first part when it is missing or stale before going on.
     */
    suspend fun loadToTheEnd(list: LibraryListLoader, key: String, size: Int) {
        if (status.current() != ConnectivityState.NoConnection) failures.update { it - key }
        val first = list.firstLoad(size)
        var waiting = first is AppResult.Failure
        var firstFailed = first is AppResult.Failure
        if (first is AppResult.Failure) failures.update { it + (key to first.error) }
        combine(status.state, resumes.map { it[key] ?: 0 }.distinctUntilChanged()) { state, _ -> state }
            .collectLatest { state ->
                if (waiting) {
                    waiting = false
                    return@collectLatest
                }
                if (state == ConnectivityState.NoConnection) return@collectLatest
                failures.update { it - key }
                if (firstFailed && list.needsFirstLoad()) {
                    val head = list.refresh(size, notify = false)
                    if (head is AppResult.Failure) {
                        failures.update { it + (key to head.error) }
                        return@collectLatest
                    }
                }
                firstFailed = false
                do {
                    val result = list.loadNext(size)
                    if (result is AppResult.Failure) failures.update { it + (key to result.error) }
                } while (result is AppResult.Success && !result.value)
            }
    }
}
