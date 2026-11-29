package party.maigo.music.core.data.home

import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.Fetched
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.database.dao.HomeBrowseWrite
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.HomeListWrite
import party.maigo.music.core.database.dao.HomePicksWrite
import party.maigo.music.core.database.dao.HomeSnapshot
import party.maigo.music.core.database.dao.HomeStarredWrite
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.ArtistCard
import party.maigo.music.core.model.home.CategoryTile
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.GenreRow
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.CatalogKind
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

/**
 * The home: the quick picks (tracks), the recent-activity rows (recent, latest from the most played artists, new
 * albums), the new-account sections (random albums, artists, the albums of the two main genres) and the category
 * tiles. A refresh reads [OutboxFlusher.settled] before its calls and again in the
 * write: when the flusher settled a line meanwhile, the answers may predate a favorite change, so they are written
 * but stamped stale.
 */
class DefaultHomeRepository @Inject constructor(
    private val dao: HomeDao,
    private val provider: MusicProvider,
    private val refresher: PageRefresher,
    private val flusher: OutboxFlusher,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : HomeRepository {
    private val mapper = CatalogMapper(clock)

    /**
     * One invalidation per committed write on a table the home reads triggers one transactional [HomeDao.snapshot],
     * so a refresh costs one read and an emission never mixes the state before and after it. Triggers arriving while
     * a snapshot is read are conflated.
     */
    override fun observeHome(serverId: String): Flow<HomeContent> = dao.observeHomeInvalidation(serverId)
        .conflate()
        .map { dao.snapshot(serverId, ROW_SIZE, MAX_TILES, listLimit = MAX_STORED_SIZE).toContent(serverId) }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)

    /**
     * An album shows in the first section that has it, in display order: the quick-access tiles, Recent, Latest from
     * the most played artists, New albums, Random, then the genre rows. The lists are fetched larger than their row
     * ([FETCH_SIZES]), so a row is cut at [ROW_SIZE] after the albums already shown are skipped.
     */
    private fun HomeSnapshot.toContent(serverId: String): HomeContent {
        val shown = mutableSetOf<String>()

        fun List<AlbumEntity>.section(): List<AlbumCard> = distinctBy { it.id }
            .filter { it.id !in shown }
            .take(ROW_SIZE)
            .onEach { shown += it.id }
            .map { it.toCard(serverId, albumArtistIds[it.id]) }

        val tiles = tiles(serverId, starredTrackCount, playlists, recent.distinctBy { it.id }, albumArtistIds)
        shown += tiles.filterIsInstance<HomeTile.AlbumTile>().map { it.id }
        val recentCards = recent.section()
        val latestCards = latest.section()
        val newestCards = newest.section()
        val randomCards = random.section()
        return HomeContent(
            tiles = tiles,
            categoryTiles = categoryTiles(tiles.isEmpty() && lists.isNotEmpty(), genres),
            quickPicks = picks.map { with(HomeMapping) { it.toQuickPick(serverId) } },
            recent = recentCards,
            latestFromTopArtists = latestCards,
            newest = newestCards,
            random = randomCards,
            artists = artists.map { ArtistCard(it.id, it.name, cover(serverId, it.coverArtId)) },
            genreRows = genreAlbums
                .map { row -> GenreRow(row.name, row.albums.section()) }
                .filter { it.albums.isNotEmpty() },
            isEmptyCache = lists.isEmpty()
        )
    }

    /** `Au hasard` then the main genres, only on an account whose quick access has nothing to show. */
    private fun categoryTiles(wanted: Boolean, genres: List<GenreEntity>): List<CategoryTile> =
        if (wanted) listOf(CategoryTile.Random) + genres.map { CategoryTile.GenreTile(it.id) } else emptyList()

    private fun tiles(
        serverId: String,
        starredCount: Int,
        playlists: List<PlaylistEntity>,
        recent: List<AlbumEntity>,
        albumArtistIds: Map<String, String>
    ): List<HomeTile> = buildList {
        if (starredCount > 0) add(HomeTile.Favorites)
        playlists.forEach { add(HomeTile.PlaylistTile(it.id, it.name, cover(serverId, it.coverArtId))) }
        recent.distinctBy { it.id }.forEach {
            add(HomeTile.AlbumTile(it.id, it.name, cover(serverId, it.coverArtId), albumArtistIds[it.id]))
        }
    }.take(MAX_TILES)

    private fun AlbumEntity.toCard(serverId: String, artistId: String?) =
        AlbumCard(id, name, displayArtist, cover(serverId, coverArtId), artistId)

    private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }

    /** True when a home list (albums or quick picks) is missing or was fetched over 15 minutes ago. */
    internal suspend fun isStale(serverId: String): Boolean = withContext(dispatchers.io) {
        val fetched = dao.observeLists(serverId).first().associate { it.list to it.fetchedAt }
        val now = clock.nowEpochMillis()
        LISTS.any { list -> fetched[list]?.let { now - it > MAX_AGE_MILLIS } ?: true }
    }

    /**
     * The shared refresh rules ([PageRefresher], key [HOME_KEY]), with the home's own freshness: the album lists and
     * the quick picks, each stamped in `home_lists`; the artists row and the genre lists are written with them.
     */
    override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> = refresher.refresh(
        serverId = serverId,
        key = HOME_KEY,
        force = force,
        isFresh = { !isStale(serverId) },
        fetch = ::fetchAll,
        write = { fetched, now -> write(serverId, fetched, now) }
    )

    @Suppress("LongParameterList") // one field per call of the series
    private class HomeFetch(
        val lists: Map<String, List<AlbumDto>>,
        val randomSongs: List<SongDto>,
        val starred: Starred2Dto,
        val playlists: List<PlaylistDto>,
        val genres: List<GenreDto>,
        val artists: List<ArtistDto>,
        val settledBefore: Long
    )

    /** The whole series, or the first error: the genre lists need the genres, so they follow the first calls. */
    private suspend fun fetchAll(credentials: ServerCredentials): Fetched<HomeFetch> = coroutineScope {
        val settledBefore = flusher.settled()
        val lists = LIST_TYPES.map { (list, type) ->
            list to async { provider.albumList(credentials, type, FETCH_SIZES.getValue(list), 0) }
        }
        val randomSongs = async { provider.randomSongs(credentials, RANDOM_SONGS_SIZE) }
        val starred = async { provider.starred(credentials) }
        val playlists = async { provider.playlists(credentials) }
        val genres = async { provider.genres(credentials) }
        val artists = async { provider.searchPage(credentials, CatalogKind.Artist, 0, ROW_SIZE) }
        val listResults = lists.map { (list, call) -> list to call.await() }
        val randomSongsResult = randomSongs.await()
        val starredResult = starred.await()
        val playlistsResult = playlists.await()
        val genresResult = genres.await()
        val artistsResult = artists.await()
        val firstFailed = (
            listResults.map { it.second } + randomSongsResult + starredResult + playlistsResult + genresResult +
                artistsResult
            )
            .any { it is AppResult.Failure }
        // The genre lists only follow a first series that succeeded: a failure writes nothing anyway.
        val genreNames = if (firstFailed) {
            emptyList()
        } else {
            HomeMapping.mainGenreNames(
                (genresResult as AppResult.Success).value
            )
        }
        val genreResults = genreNames.map { name ->
            HomeListType.genre(name) to async {
                provider.albumList(credentials, AlbumListQuery.ByGenre(name), GENRE_FETCH_SIZE, 0)
            }
        }.map { (list, call) -> list to call.await() }
        val results = listResults.map { it.second } + genreResults.map { it.second } +
            listOf(randomSongsResult, starredResult, playlistsResult, genresResult, artistsResult)
        val failures = results.filterIsInstance<AppResult.Failure>()
        // Any network failure tells the server does not answer, whatever the other calls said.
        val networkFailure = failures.firstOrNull { ServerReachability.isNetworkFailure(it.error) }?.error
        val result = failures.firstOrNull() ?: AppResult.Success(
            HomeFetch(
                lists = HomeMapping.storedLists(
                    (listResults + genreResults).associate { (list, result) ->
                        list to (result as AppResult.Success).value
                    }
                ),
                randomSongs = (randomSongsResult as AppResult.Success).value,
                starred = (starredResult as AppResult.Success).value,
                playlists = (playlistsResult as AppResult.Success).value,
                genres = (genresResult as AppResult.Success).value,
                artists = (artistsResult as AppResult.Success).value.artists,
                settledBefore = settledBefore
            )
        )
        Fetched(result, networkFailure)
    }

    /** One transaction; a failure is turned into a storage error by the refresher. */
    private suspend fun write(serverId: String, fetched: HomeFetch, now: Long) {
        dao.writeHome(
            serverId = serverId,
            fetchedAt = now,
            lists = fetched.lists.map { (list, dtos) ->
                val albums = dtos.map { it.toWrite(mapper, serverId, now) }
                val entries = albums.mapIndexed { i, a -> HomeListEntryEntity(serverId, list, i, a.album.id) }
                HomeListWrite(list, albums, entries)
            },
            playlists = fetched.playlists.map { mapper.playlist(serverId, it, now) },
            starred = HomeStarredWrite(
                artists = fetched.starred.artist.map { mapper.artist(serverId, it, now) },
                albums = fetched.starred.album.map { it.toWrite(mapper, serverId, now) },
                tracks = fetched.starred.song.map { dto ->
                    mapper.song(serverId, dto, now).let { TrackWrite(it.track, it.artists, it.genres, it.trackGenres) }
                }
            ),
            browse = HomeBrowseWrite(
                artists = fetched.artists.map { mapper.artist(serverId, it, now) },
                genres = HomeMapping.usableGenres(fetched.genres).map {
                    GenreEntity(serverId, it.value, it.albumCount, it.songCount)
                }
            ),
            fresh = flusher.settled() == fetched.settledBefore,
            picks = HomePicksWrite(
                HomeMapping.quickPicks(fetched.randomSongs).map { dto ->
                    mapper.song(serverId, dto, now).let { TrackWrite(it.track, it.artists, it.genres, it.trackGenres) }
                }
            )
        )
    }

    private companion object {
        const val ROW_SIZE = 20
        const val GENRE_FETCH_SIZE = 40
        const val MAX_TILES = 8
        const val MAX_AGE_MILLIS = PageRefresher.MAX_AGE_MILLIS
        const val HOME_KEY = "home"
        const val RANDOM_SONGS_SIZE = 100
        val LIST_TYPES = listOf(
            HomeListType.RECENT to AlbumListQuery.Recent,
            HomeListType.FREQUENT to AlbumListQuery.Frequent,
            HomeListType.NEWEST to AlbumListQuery.Newest,
            HomeListType.RANDOM to AlbumListQuery.Random
        )
        val LISTS = listOf(
            HomeListType.RECENT,
            HomeListType.LATEST,
            HomeListType.NEWEST,
            HomeListType.RANDOM,
            HomeListType.PICKS
        )

        /**
         * Sizes asked from the server. Most played only gives the top artists. New albums are asked at 300 to find
         * the ones by those artists; the stored sizes below are what a row can use once the albums of the sections
         * before it are skipped (Recent loses at most the 8 tiles, Latest those and Recent, New albums those and
         * Latest). Random and the genre lists are drawn from the whole library, so a margin is enough. The artist
         * query of the snapshot is chunked by 500 ids, so a bigger size never reaches SQLite's variable limit.
         */
        val FETCH_SIZES = mapOf(
            HomeListType.RECENT to 30,
            HomeListType.FREQUENT to 50,
            HomeListType.NEWEST to 300,
            HomeListType.RANDOM to 40
        )
        val MAX_STORED_SIZE = maxOf(
            FETCH_SIZES.getValue(HomeListType.RECENT),
            HomeMapping.LATEST_STORED_SIZE,
            HomeMapping.NEWEST_STORED_SIZE,
            FETCH_SIZES.getValue(HomeListType.RANDOM),
            GENRE_FETCH_SIZE
        )
    }
}
