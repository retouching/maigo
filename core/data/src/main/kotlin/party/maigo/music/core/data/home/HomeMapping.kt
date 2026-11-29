package party.maigo.music.core.data.home

import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.catalog.IsoTime
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.HomeTrackArtist
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.QuickPick
import party.maigo.music.core.model.home.QuickPickArtist
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/** Pure rules of the home refresh. */
internal object HomeMapping {
    /** Songs kept by the quick picks. */
    const val PICKS_SIZE = 25

    /** Albums stored for the new albums list and the latest list. */
    const val NEWEST_STORED_SIZE = 70
    const val LATEST_STORED_SIZE = 50

    /**
     * The quick picks of the random [songs]: the ones already played (`playCount` above 0) first, the most recently
     * played first (`played`), a song with no usable date after the dated ones by play count (stable on a tie); then
     * the unplayed ones in server order. Duplicates are dropped, at most [limit] songs are kept.
     */
    fun quickPicks(songs: List<SongDto>, limit: Int = PICKS_SIZE): List<SongDto> {
        val (played, unplayed) = songs.distinctBy { it.id }.partition { it.playCount > 0 }
        val ordered = played.sortedWith(
            compareByDescending<SongDto> { IsoTime.epochMillis(it.played) ?: Long.MIN_VALUE }
                .thenByDescending { it.playCount }
        )
        return (ordered + unplayed).take(limit)
    }

    /** The first artist of each album of [frequent] (most played first), once each, in order of appearance. */
    fun topArtistIds(frequent: List<AlbumDto>): List<String> = frequent.mapNotNull { it.firstArtistId() }.distinct()

    /** The albums of [newest] whose first artist is one of [artistIds], in the order of [newest]. */
    fun latestAlbums(newest: List<AlbumDto>, artistIds: Collection<String>): List<AlbumDto> {
        val wanted = artistIds.toSet()
        return newest.filter { album -> album.firstArtistId()?.let { it in wanted } == true }
    }

    /**
     * The lists to write: the fetched ones, except Most played, which only gives the top artists; and the latest
     * albums, the newest ones by those artists. The new albums keep their first [NEWEST_STORED_SIZE] only.
     */
    fun storedLists(fetched: Map<String, List<AlbumDto>>): Map<String, List<AlbumDto>> {
        val newest = fetched.getValue(HomeListType.NEWEST)
        val topArtists = topArtistIds(fetched.getValue(HomeListType.FREQUENT))
        return fetched - HomeListType.FREQUENT + mapOf(
            HomeListType.NEWEST to newest.take(NEWEST_STORED_SIZE),
            HomeListType.LATEST to latestAlbums(newest, topArtists).take(LATEST_STORED_SIZE)
        )
    }

    fun TrackEntity.toQuickPick(serverId: String, artists: List<HomeTrackArtist> = emptyList()) = QuickPick(
        id,
        title,
        displayArtist,
        coverArtId?.let { CoverArt(serverId, it) },
        albumId,
        starredAt != null,
        artists.map { QuickPickArtist(it.artistId, it.name) }
    )

    private fun AlbumDto.firstArtistId(): String? =
        artists.firstNotNullOfOrNull { it.id?.takeIf(String::isNotBlank) } ?: artistId?.takeIf(String::isNotBlank)

    /** The genres that get a carousel: the first ones of the main genres (most albums, then name). */
    fun mainGenreNames(genres: List<GenreDto>): List<String> = usableGenres(genres)
        .take(HomeDao.GENRE_ROWS).map { it.value }

    /** The genres worth a counter row: a name and at least one album, most albums first then by name. */
    fun usableGenres(genres: List<GenreDto>): List<GenreDto> = genres
        .filter { it.value.isNotBlank() && it.albumCount > 0 }
        .distinctBy { it.value }
        .sortedWith(compareByDescending<GenreDto> { it.albumCount }.thenBy { it.value })
}

internal fun AlbumDto.toWrite(mapper: CatalogMapper, serverId: String, now: Long): AlbumWrite =
    mapper.album(serverId, this, now).let { AlbumWrite(it.album, it.artists, it.genres, it.albumGenres) }
