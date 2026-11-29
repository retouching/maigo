package party.maigo.music.core.data.home

import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.GenreDto

/** Pure rules of the home refresh. */
internal object HomeMapping {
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
