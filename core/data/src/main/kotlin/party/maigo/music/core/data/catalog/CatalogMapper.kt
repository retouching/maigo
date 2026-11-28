package party.maigo.music.core.data.catalog

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.text.SearchNormalizer
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.GenreRefDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/** An album row with its artist and genre links ([genres] are the genre rows the links point to). */
class MappedAlbum(
    val album: AlbumEntity,
    val artists: List<AlbumArtistEntity>,
    val genres: List<GenreEntity>,
    val albumGenres: List<AlbumGenreEntity>
)

/** A track row with its artist and genre links ([genres] are the genre rows the links point to). */
class MappedTrack(
    val track: TrackEntity,
    val artists: List<TrackArtistEntity>,
    val genres: List<GenreEntity>,
    val trackGenres: List<TrackGenreEntity>
)

/**
 * Maps catalog responses to cache rows. Pure: no I/O. `path`, `comment` and `artistImageUrl` are never decoded,
 * so no row holds them. [fetchedAt] defaults to the clock at call time; pass one value to stamp a whole refresh.
 */
class CatalogMapper(private val clock: Clock) {
    fun album(serverId: String, dto: AlbumDto, fetchedAt: Long = clock.nowEpochMillis()): MappedAlbum {
        val display = dto.displayArtist ?: dto.artist ?: ""
        val genreIds = genreIds(dto.genres, dto.genre)
        val album = AlbumEntity(
            serverId = serverId,
            id = dto.id,
            name = dto.name,
            nameNorm = SearchNormalizer.normalize(dto.name),
            sortName = dto.sortName,
            displayArtist = display,
            displayArtistNorm = SearchNormalizer.normalize(display),
            year = dto.year ?: dto.releaseDate?.year,
            genre = dto.genre,
            songCount = dto.songCount,
            durationMs = dto.duration * MILLIS_PER_SECOND,
            playCount = playCount(dto.playCount),
            playedAt = epochMillis(dto.played),
            createdAt = epochMillis(dto.created),
            starredAt = epochMillis(dto.starred),
            coverArtId = dto.coverArt,
            musicBrainzId = dto.musicBrainzId,
            isCompilation = dto.isCompilation,
            fetchedAt = fetchedAt
        )
        return MappedAlbum(
            album = album,
            artists = artistIds(dto.artists, dto.artistId)
                .mapIndexed { i, id -> AlbumArtistEntity(serverId, dto.id, id, ArtistRole.ALBUM_ARTIST.name, i) },
            genres = genreIds.map { GenreEntity(serverId, it) },
            albumGenres = genreIds.map { AlbumGenreEntity(serverId, dto.id, it) }
        )
    }

    fun song(serverId: String, dto: SongDto, fetchedAt: Long = clock.nowEpochMillis()): MappedTrack {
        val display = dto.displayArtist ?: dto.artist ?: ""
        val genreIds = genreIds(dto.genres, dto.genre)
        val track = TrackEntity(
            serverId = serverId,
            id = dto.id,
            albumId = dto.albumId,
            title = dto.title,
            titleNorm = SearchNormalizer.normalize(dto.title),
            sortTitle = dto.sortName,
            displayArtist = display,
            displayArtistNorm = SearchNormalizer.normalize(display),
            trackNumber = dto.track,
            discNumber = dto.discNumber,
            year = dto.year,
            genre = dto.genre,
            durationMs = dto.duration * MILLIS_PER_SECOND,
            bitRate = dto.bitRate,
            suffix = dto.suffix,
            contentType = dto.contentType,
            sizeBytes = dto.size,
            playCount = playCount(dto.playCount),
            playedAt = epochMillis(dto.played),
            starredAt = epochMillis(dto.starred),
            coverArtId = dto.coverArt,
            replayGainTrackDb = dto.replayGain?.trackGain,
            replayGainAlbumDb = dto.replayGain?.albumGain,
            replayGainTrackPeak = dto.replayGain?.trackPeak,
            replayGainAlbumPeak = dto.replayGain?.albumPeak,
            musicBrainzId = dto.musicBrainzId,
            createdAt = epochMillis(dto.created),
            fetchedAt = fetchedAt
        )
        val artists = artistIds(dto.artists, dto.artistId)
            .mapIndexed { i, id -> TrackArtistEntity(serverId, dto.id, id, ArtistRole.ARTIST.name, i) }
        val albumArtists = artistIds(dto.albumArtists, null)
            .mapIndexed { i, id -> TrackArtistEntity(serverId, dto.id, id, ArtistRole.ALBUM_ARTIST.name, i) }
        return MappedTrack(
            track = track,
            artists = artists + albumArtists,
            genres = genreIds.map { GenreEntity(serverId, it) },
            trackGenres = genreIds.map { TrackGenreEntity(serverId, dto.id, it) }
        )
    }

    fun playlist(serverId: String, dto: PlaylistDto, fetchedAt: Long = clock.nowEpochMillis()) = PlaylistEntity(
        serverId = serverId,
        id = dto.id,
        name = dto.name,
        ownerName = dto.owner,
        isPublic = dto.public,
        songCount = dto.songCount,
        durationMs = dto.duration * MILLIS_PER_SECOND,
        changedAt = epochMillis(dto.changed),
        coverArtId = dto.coverArt,
        fetchedAt = fetchedAt
    )

    fun artist(serverId: String, dto: ArtistDto, fetchedAt: Long = clock.nowEpochMillis()) = ArtistEntity(
        serverId = serverId,
        id = dto.id,
        name = dto.name,
        nameNorm = SearchNormalizer.normalize(dto.name),
        sortName = dto.sortName,
        albumCount = dto.albumCount,
        starredAt = epochMillis(dto.starred),
        coverArtId = dto.coverArt,
        musicBrainzId = dto.musicBrainzId,
        roles = dto.roles.joinToString(","),
        fetchedAt = fetchedAt
    )

    /** Ids of [refs] in order, or the lone [fallbackId] when the server sent no list. */
    private fun artistIds(refs: List<ArtistRefDto>, fallbackId: String?): List<String> {
        val ids = refs.mapNotNull { it.id?.takeIf(String::isNotBlank) }.distinct()
        return ids.ifEmpty { listOfNotNull(fallbackId?.takeIf(String::isNotBlank)) }
    }

    /** Distinct genre names of [refs], or the lone [fallback] name when the server sent no list. */
    private fun genreIds(refs: List<GenreRefDto>, fallback: String?): List<String> {
        val names = refs.mapNotNull { it.name?.takeIf(String::isNotBlank) }.distinct()
        return names.ifEmpty { listOfNotNull(fallback?.takeIf(String::isNotBlank)) }
    }

    /** ISO 8601 (any fraction length, up to nanoseconds) to epoch millis; null when absent, unparsable or pre-1970. */
    private fun epochMillis(iso: String?): Long? {
        val instant = iso?.takeIf(String::isNotBlank)?.let { parseInstant(it) }
        val millis = try {
            instant?.toEpochMilli()
        } catch (_: ArithmeticException) {
            null
        }
        return millis?.takeIf { it > 0 }
    }

    private fun playCount(value: Long): Int = value.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    private fun parseInstant(iso: String): Instant? = try {
        Instant.parse(iso)
    } catch (_: DateTimeParseException) {
        try {
            OffsetDateTime.parse(iso).toInstant()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
    }
}
