package party.maigo.music.core.network.opensubsonic.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Catalog DTOs. Every field has a default (the server omits empty values and sends `{}` for empty containers)
 * and unknown keys are ignored. `path`, `comment` and `artistImageUrl` are deliberately not declared: they are
 * personal or contain signed URLs, so they are never decoded. Dates stay ISO 8601 strings here (nanosecond
 * precision); `:core:data` converts them.
 */

@Serializable
data class ArtistRefDto(val id: String? = null, val name: String? = null)

@Serializable
data class GenreRefDto(val name: String? = null)

@Serializable
data class ReplayGainDto(
    val trackGain: Double? = null,
    val albumGain: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null
)

/** `{year, month, day}`, each part absent when unknown; the whole object is `{}` when there is no date. */
@Serializable
data class ReleaseDateDto(val year: Int? = null, val month: Int? = null, val day: Int? = null)

@Serializable
data class ArtistDto(
    val id: String = "",
    val name: String = "",
    val sortName: String? = null,
    val albumCount: Int = 0,
    val starred: String? = null,
    val coverArt: String? = null,
    val musicBrainzId: String? = null,
    val roles: List<String> = emptyList()
)

@Serializable
data class AlbumDto(
    val id: String = "",
    val name: String = "",
    val sortName: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val displayArtist: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val year: Int? = null,
    val genre: String? = null,
    val genres: List<GenreRefDto> = emptyList(),
    val songCount: Int = 0,
    val duration: Int = 0,
    val playCount: Long = 0,
    val played: String? = null,
    val created: String? = null,
    val starred: String? = null,
    val coverArt: String? = null,
    val musicBrainzId: String? = null,
    val isCompilation: Boolean = false,
    val releaseDate: ReleaseDateDto? = null
)

@Serializable
data class SongDto(
    val id: String = "",
    val albumId: String? = null,
    val artistId: String? = null,
    val title: String = "",
    val sortName: String? = null,
    val artist: String? = null,
    val displayArtist: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val albumArtists: List<ArtistRefDto> = emptyList(),
    val track: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val genres: List<GenreRefDto> = emptyList(),
    val duration: Int = 0,
    val bitRate: Int? = null,
    val suffix: String? = null,
    val contentType: String? = null,
    val size: Long? = null,
    val playCount: Long = 0,
    val played: String? = null,
    val created: String? = null,
    val starred: String? = null,
    val coverArt: String? = null,
    val musicBrainzId: String? = null,
    val replayGain: ReplayGainDto? = null
)

/** `getAlbum`: the album fields and its `song` list sit at the same level in the JSON. */
@Serializable
data class AlbumWithSongsDto(
    val id: String = "",
    val name: String = "",
    val sortName: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val displayArtist: String? = null,
    val artists: List<ArtistRefDto> = emptyList(),
    val year: Int? = null,
    val genre: String? = null,
    val genres: List<GenreRefDto> = emptyList(),
    val songCount: Int = 0,
    val duration: Int = 0,
    val playCount: Long = 0,
    val played: String? = null,
    val created: String? = null,
    val starred: String? = null,
    val coverArt: String? = null,
    val musicBrainzId: String? = null,
    val isCompilation: Boolean = false,
    val releaseDate: ReleaseDateDto? = null,
    val song: List<SongDto> = emptyList()
) {
    fun toAlbumDto() = AlbumDto(
        id = id,
        name = name,
        sortName = sortName,
        artist = artist,
        artistId = artistId,
        displayArtist = displayArtist,
        artists = artists,
        year = year,
        genre = genre,
        genres = genres,
        songCount = songCount,
        duration = duration,
        playCount = playCount,
        played = played,
        created = created,
        starred = starred,
        coverArt = coverArt,
        musicBrainzId = musicBrainzId,
        isCompilation = isCompilation,
        releaseDate = releaseDate
    )
}

/** `searchResult3`: `{}` when nothing matches, with only the requested kind present otherwise. */
@Serializable
data class SearchResult3Dto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList()
)

@Serializable
data class AlbumList2Dto(val album: List<AlbumDto> = emptyList())

/** `starred2`: `{}` when nothing is starred. */
@Serializable
data class Starred2Dto(
    val artist: List<ArtistDto> = emptyList(),
    val album: List<AlbumDto> = emptyList(),
    val song: List<SongDto> = emptyList()
)

@Serializable
data class PlaylistDto(
    val id: String = "",
    val name: String = "",
    val owner: String? = null,
    val public: Boolean = false,
    val songCount: Int = 0,
    val duration: Int = 0,
    val changed: String? = null,
    val created: String? = null,
    val coverArt: String? = null
)

/** `playlists`: `{}` when the user has none. */
@Serializable
data class PlaylistsDto(val playlist: List<PlaylistDto> = emptyList())

@Serializable
data class PlaylistWithEntriesDto(
    val id: String = "",
    val name: String = "",
    val owner: String? = null,
    val public: Boolean = false,
    val songCount: Int = 0,
    val duration: Int = 0,
    val changed: String? = null,
    val created: String? = null,
    val coverArt: String? = null,
    val entry: List<SongDto> = emptyList()
)

@Serializable
data class ScanStatusDto(val scanning: Boolean = false, val count: Long = 0, val lastScan: String? = null)

@Serializable
data class ExtensionDto(val name: String = "", val versions: List<Int> = emptyList())

/** `getArtist`: the artist fields and its `album` list sit at the same level in the JSON. */
@Serializable
data class ArtistWithAlbumsDto(
    val id: String = "",
    val name: String = "",
    val sortName: String? = null,
    val albumCount: Int = 0,
    val starred: String? = null,
    val coverArt: String? = null,
    val musicBrainzId: String? = null,
    val album: List<AlbumDto> = emptyList()
)

/** One letter of the `getArtists` index; `artist` is absent for an empty letter. */
@Serializable
data class ArtistIndexDto(val name: String? = null, val artist: List<ArtistDto> = emptyList())

/** `getArtists`: `lastModified` and `ignoredArticles` are not declared, so they are never decoded. */
@Serializable
data class ArtistsIndexDto(val index: List<ArtistIndexDto> = emptyList())

/** One `getGenres` entry: the name is the `value` field. */
@Serializable
data class GenreDto(val value: String = "", val songCount: Int = 0, val albumCount: Int = 0)

/** `genres`: `{}` when the library has none. */
@Serializable
data class GenresDto(val genre: List<GenreDto> = emptyList())

/** `songsByGenre`: `{}` when no song matches. */
@Serializable
data class SongsByGenreDto(val song: List<SongDto> = emptyList())

/** `randomSongs`: `{}` when the library has no song. */
@Serializable
data class RandomSongsDto(val song: List<SongDto> = emptyList())

/** What the catalog calls carry that matters here. */
@Serializable
internal data class CatalogResponseDto(
    val status: String = "",
    val error: SubsonicErrorDto? = null,
    val searchResult3: SearchResult3Dto? = null,
    val albumList2: AlbumList2Dto? = null,
    val album: AlbumWithSongsDto? = null,
    val artist: ArtistWithAlbumsDto? = null,
    val genres: GenresDto? = null,
    val songsByGenre: SongsByGenreDto? = null,
    val randomSongs: RandomSongsDto? = null,
    val starred2: Starred2Dto? = null,
    val playlists: PlaylistsDto? = null,
    val playlist: PlaylistWithEntriesDto? = null,
    val scanStatus: ScanStatusDto? = null,
    val openSubsonicExtensions: List<ExtensionDto>? = null,
    val artists: ArtistsIndexDto? = null
)

@Serializable
internal data class CatalogEnvelopeDto(@SerialName("subsonic-response") val response: CatalogResponseDto)
