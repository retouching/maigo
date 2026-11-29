package party.maigo.music.core.data.search

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.text.SearchNormalizer
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.dao.RecentSearchDao
import party.maigo.music.core.database.dao.SearchDao
import party.maigo.music.core.database.dao.SearchHit
import party.maigo.music.core.database.dao.SearchKind
import party.maigo.music.core.database.dao.SearchRowsDao
import party.maigo.music.core.database.search.SearchLimits
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.search.RecentSearch
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto

/**
 * The cache is read with the FTS5 index ([SearchDao]); the server answer is written to Room ([SearchRowsDao]) and the
 * results are rebuilt from the rows, so a star toggled meanwhile shows. The server rules follow `PageRefresher`
 * (`ServerReachability` hears a failure to get an answer, a success clears it; rejected credentials sign out), but no
 * lock, freshness or shared failure: every query asks once.
 *
 * An answer is written only if [OutboxFlusher.settled] did not move during the call: it may predate a star the
 * server took, and a write would undo it. Such an answer is dropped (the cache results stay), the next query asks
 * again.
 */
@Suppress("LongParameterList", "TooManyFunctions") // the DAOs and the server rules shared with page refreshes
class DefaultSearchRepository
@Inject
constructor(
    private val searchDao: SearchDao,
    private val rowsDao: SearchRowsDao,
    private val recentDao: RecentSearchDao,
    private val provider: MusicProvider,
    private val servers: ServerRepository,
    private val connectivity: ConnectivityMonitor,
    private val reachability: ServerReachability,
    private val session: SessionEvents,
    private val flusher: OutboxFlusher,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : SearchRepository {
    private val mapper = CatalogMapper(clock)

    /** The server side of one query: [pending] during the call, then the answer's ids in the server's order. */
    private data class ServerState(
        val pending: Boolean = false,
        val tracks: List<String> = emptyList(),
        val artists: List<String> = emptyList(),
        val albums: List<String> = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun results(serverId: String, query: String): Flow<SearchResults> {
        val text = query.trim()
        if (SearchNormalizer.normalize(text).isEmpty()) return flowOf(SearchResults.Empty)
        return channelFlow {
            // Pending from the start of the debounce when the server will be asked, so no empty answer flashes.
            val server = MutableStateFlow(ServerState(pending = mayAsk(serverId, text)))
            launch { askServer(serverId, text, server) }
            combine(rowsDao.observeInvalidation(), server) { _, state -> state }
                .mapLatest { read(serverId, text, it) }
                .distinctUntilChanged()
                .collect { send(it) }
        }.flowOn(dispatchers.io)
    }

    /**
     * Asks the server once the query stayed 300 ms, from 2 characters. A write skipped because a send settled meanwhile
     * is tried once more with a fresh answer, then given up.
     */
    private suspend fun askServer(serverId: String, query: String, state: MutableStateFlow<ServerState>) {
        delay(DEBOUNCE_MILLIS)
        val credentials = credentialsToAsk(serverId, query)
        if (credentials == null) {
            state.update { it.copy(pending = false) }
            return
        }
        state.update { it.copy(pending = true) }
        try {
            repeat(MAX_ATTEMPTS) { if (askOnce(serverId, query, credentials, state)) return }
        } finally {
            state.update { it.copy(pending = false) }
        }
    }

    /** The credentials when the server may be asked: online, reachable, signed in and a long enough query. */
    private suspend fun credentialsToAsk(serverId: String, query: String): ServerCredentials? =
        if (mayAsk(serverId, query)) (servers.credentials(serverId) as? AppResult.Success)?.value else null

    private suspend fun mayAsk(serverId: String, query: String): Boolean {
        val normalized = SearchNormalizer.normalize(query)
        return normalized.codePointCount(0, normalized.length) >= MIN_SERVER_LENGTH &&
            connectivity.isOnline() &&
            !reachability.unreachable.value &&
            !session.isSignedOut(serverId)
    }

    /** True when done (answered or failed); false when the answer overlapped a send and is not to be written. */
    private suspend fun askOnce(
        serverId: String,
        query: String,
        credentials: ServerCredentials,
        state: MutableStateFlow<ServerState>
    ): Boolean {
        val settledBefore = flusher.settled()
        val result = provider.search(credentials, query, ARTISTS, ALBUMS, TRACKS)
        // A query replaced during the call must neither write nor mark the server.
        currentCoroutineContext().ensureActive()
        return when (result) {
            is AppResult.Failure -> {
                failed(serverId, result.error)
                true
            }
            is AppResult.Success -> {
                reachability.reportSuccess()
                val unchanged = flusher.settled() == settledBefore
                if (unchanged) {
                    state.value =
                        if (write(serverId, result.value)) result.value.toState() else ServerState()
                }
                unchanged
            }
        }
    }

    private suspend fun failed(serverId: String, error: DomainError) {
        reachability.reportFailure(error)
        if (error == DomainError.Unauthorized) session.credentialsRejected(serverId)
    }

    /** True when the rows were written. A storage failure is logged by its type only: the cache stays as it was. */
    private suspend fun write(serverId: String, answer: SearchResult3Dto): Boolean = try {
        val now = clock.nowEpochMillis()
        rowsDao.write(
            serverId = serverId,
            artists = answer.artist.map { mapper.artist(serverId, it, now) },
            albums = answer.album.map { mapper.album(serverId, it, now).toWrite() },
            tracks = answer.song.map { mapper.song(serverId, it, now).toWrite() }
        )
        true
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logger.warn(TAG, "Search rows not written (${e::class.java.simpleName})")
        false
    }

    private fun SearchResult3Dto.toState() = ServerState(
        pending = false,
        tracks = song.map { it.id }.distinct(),
        artists = artist.map { it.id }.distinct(),
        albums = album.map { it.id }.distinct()
    )

    private suspend fun read(serverId: String, query: String, server: ServerState): SearchResults {
        val hits = searchDao.search(serverId, query, LIMITS)
        fun ids(kind: SearchKind, fromServer: List<String>) =
            (hits.filter { it.kind == kind }.map(SearchHit::id) + fromServer).distinct()
        val trackIds = ids(SearchKind.TRACK, server.tracks)
        val artistIds = ids(SearchKind.ARTIST, server.artists)
        val albumIds = ids(SearchKind.ALBUM, server.albums)
        val rows = rowsDao.rows(serverId, trackIds, albumIds, artistIds)
        val trackLinks = rows.trackArtists.groupBy({ it.ownerId }, { it.artistId })
        val albumLinks = rows.albumArtists.groupBy({ it.ownerId }, { it.artistId })
        val albumArtist = albumLinks.mapValues { it.value.first() }
        val byTrack = rows.tracks.associateBy { it.id }
        val byArtist = rows.artists.associateBy { it.id }
        val byAlbum = rows.albums.associateBy { it.id }
        return SearchResults(
            tracks = trackIds.mapNotNull { id ->
                byTrack[id]?.let { track ->
                    val links = trackLinks[id] ?: albumLinks[track.albumId].orEmpty()
                    track.toResult(serverId, links, rows.linkedArtistNames)
                }
            },
            artists = artistIds.mapNotNull { byArtist[it]?.toResult(serverId) },
            albums = albumIds.mapNotNull { byAlbum[it]?.toResult(serverId, albumArtist[it]) },
            isServerPending = server.pending
        )
    }

    override fun observeRecent(serverId: String): Flow<List<RecentSearch>> =
        recentDao.observe(serverId).map { lines -> lines.map { RecentSearch(it.query) } }.flowOn(dispatchers.io)

    override suspend fun record(serverId: String, query: String): AppResult<Unit> {
        val text = query.trim()
        val norm = SearchNormalizer.normalize(text)
        return if (norm.isEmpty()) {
            AppResult.Success(Unit)
        } else {
            storage { recentDao.record(serverId, text, norm, clock.nowEpochMillis()) }
        }
    }

    override suspend fun deleteRecent(serverId: String, query: String): AppResult<Unit> =
        storage { recentDao.delete(serverId, SearchNormalizer.normalize(query)) }

    override suspend fun clearRecent(serverId: String): AppResult<Unit> = storage { recentDao.clear(serverId) }

    private suspend fun storage(block: suspend () -> Unit): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            block()
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            AppResult.Failure(e.toStorageError())
        }
    }

    private companion object {
        const val TAG = "SearchRepository"
        const val DEBOUNCE_MILLIS = 300L
        const val ARTISTS = 20
        const val ALBUMS = 20
        const val TRACKS = 20
        const val MAX_ATTEMPTS = 2

        /** The server is asked from this many characters: one character matches too much to be worth a call. */
        const val MIN_SERVER_LENGTH = 2

        /** Cache hits read per query and kind, best first: enough for the longest list (one kind's chip). */
        val LIMITS = SearchLimits(tracks = 100, albums = 50, artists = 50)
    }
}
