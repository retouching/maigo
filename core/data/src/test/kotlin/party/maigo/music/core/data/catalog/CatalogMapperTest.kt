package party.maigo.music.core.data.catalog

import androidx.room.ColumnInfo
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.GenreRefDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.ReleaseDateDto
import party.maigo.music.core.network.opensubsonic.dto.ReplayGainDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.testing.FakeClock

class CatalogMapperTest {
    private val clock = FakeClock(9_000L)
    private val mapper = CatalogMapper(clock)

    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `an album maps its columns, normalized texts and fetch time`() {
        val dto = AlbumDto(
            id = "al1",
            name = "Étoile Brûlée",
            sortName = "Etoile",
            artist = "Zoé Nova",
            displayArtist = "Zoé Nova & Kit",
            year = 2019,
            genre = "Pop",
            songCount = 11,
            duration = 2_345,
            playCount = 7,
            played = "2026-11-20T18:04:05.123456789Z",
            created = "2026-01-02T03:04:05Z",
            starred = "2026-03-04T05:06:07.5Z",
            coverArt = "al-al1_65f",
            musicBrainzId = "mbid-1",
            isCompilation = true
        )

        val album = mapper.album("s1", dto).album

        assertEquals("s1", album.serverId)
        assertEquals("al1", album.id)
        assertEquals("Étoile Brûlée", album.name)
        assertEquals("etoile brulee", album.nameNorm)
        assertEquals("Etoile", album.sortName)
        assertEquals("Zoé Nova & Kit", album.displayArtist)
        assertEquals("zoe nova & kit", album.displayArtistNorm)
        assertEquals(2019, album.year)
        assertEquals("Pop", album.genre)
        assertEquals(11, album.songCount)
        assertEquals(2_345_000L, album.durationMs)
        assertEquals(7, album.playCount)
        assertEquals(millis("2026-11-20T18:04:05.123Z"), album.playedAt)
        assertEquals(millis("2026-01-02T03:04:05Z"), album.createdAt)
        assertEquals(millis("2026-03-04T05:06:07.5Z"), album.starredAt)
        assertEquals("al-al1_65f", album.coverArtId)
        assertEquals("mbid-1", album.musicBrainzId)
        assertEquals(true, album.isCompilation)
        assertEquals(9_000L, album.fetchedAt)
    }

    @Test
    fun `an album with absent fields maps to nulls, an empty artist and no starred time`() {
        val album = mapper.album("s1", AlbumDto(id = "al2", name = "Bare")).album

        assertNull(album.sortName)
        assertEquals("", album.displayArtist)
        assertEquals("", album.displayArtistNorm)
        assertNull(album.year)
        assertNull(album.genre)
        assertNull(album.playedAt)
        assertNull(album.createdAt)
        assertNull(album.starredAt)
        assertNull(album.coverArtId)
        assertEquals(0L, album.durationMs)
    }

    @Test
    fun `display artist falls back from displayArtist to artist`() {
        assertEquals("Solo", mapper.album("s1", AlbumDto(id = "a", artist = "Solo")).album.displayArtist)
        assertEquals(
            "Duo",
            mapper.album("s1", AlbumDto(id = "a", artist = "Solo", displayArtist = "Duo")).album.displayArtist
        )
    }

    @Test
    fun `an explicit fetch time overrides the clock`() {
        assertEquals(42L, mapper.album("s1", AlbumDto(id = "a"), fetchedAt = 42L).album.fetchedAt)
    }

    @Test
    fun `a release date object fills the year only when year is absent`() {
        val release = ReleaseDateDto(year = 2001, month = 5)

        assertEquals(2001, mapper.album("s1", AlbumDto(id = "a", releaseDate = release)).album.year)
        assertEquals(1999, mapper.album("s1", AlbumDto(id = "a", year = 1999, releaseDate = release)).album.year)
        assertNull(mapper.album("s1", AlbumDto(id = "a", releaseDate = ReleaseDateDto())).album.year)
    }

    @Test
    fun `an unparsable or pre-epoch date maps to null`() {
        val album = mapper.album(
            "s1",
            AlbumDto(id = "a", played = "not a date", created = "0001-01-01T00:00:00Z", starred = "")
        ).album

        assertNull(album.playedAt)
        assertNull(album.createdAt)
        assertNull(album.starredAt)
    }

    @Test
    fun `an album maps its artist and genre links in order`() {
        val mapped = mapper.album(
            "s1",
            AlbumDto(
                id = "al1",
                artists = listOf(ArtistRefDto("r1", "A"), ArtistRefDto("r2", "B"), ArtistRefDto(null, "C")),
                genres = listOf(GenreRefDto("Pop"), GenreRefDto("Rock"), GenreRefDto("Pop"), GenreRefDto(" "))
            )
        )

        val role = "ALBUM_ARTIST"
        assertEquals(
            listOf(AlbumArtistEntity("s1", "al1", "r1", role, 0), AlbumArtistEntity("s1", "al1", "r2", role, 1)),
            mapped.artists
        )
        assertEquals(listOf(GenreEntity("s1", "Pop"), GenreEntity("s1", "Rock")), mapped.genres)
        assertEquals(
            listOf(AlbumGenreEntity("s1", "al1", "Pop"), AlbumGenreEntity("s1", "al1", "Rock")),
            mapped.albumGenres
        )
    }

    @Test
    fun `an album without artists or genres lists falls back to artistId and genre`() {
        val mapped = mapper.album("s1", AlbumDto(id = "al1", artistId = "r9", genre = "Jazz"))

        assertEquals(listOf(AlbumArtistEntity("s1", "al1", "r9", "ALBUM_ARTIST", 0)), mapped.artists)
        assertEquals(listOf(GenreEntity("s1", "Jazz")), mapped.genres)
        assertEquals(listOf(AlbumGenreEntity("s1", "al1", "Jazz")), mapped.albumGenres)
    }

    @Test
    fun `an album without any link maps no link`() {
        val mapped = mapper.album("s1", AlbumDto(id = "al1"))

        assertEquals(emptyList<AlbumArtistEntity>(), mapped.artists)
        assertEquals(emptyList<GenreEntity>(), mapped.genres)
        assertEquals(emptyList<AlbumGenreEntity>(), mapped.albumGenres)
    }

    @Test
    fun `a song maps its columns`() {
        val dto = SongDto(
            id = "t1",
            albumId = "al1",
            title = "Café Nuit",
            sortName = "Cafe Nuit",
            artist = "Zoé Nova",
            track = 3,
            discNumber = 2,
            year = 2019,
            genre = "Pop",
            duration = 215,
            bitRate = 320,
            suffix = "mp3",
            contentType = "audio/mpeg",
            size = 8_600_000L,
            playCount = 4,
            played = "2026-11-20T18:04:05.9Z",
            created = "2026-01-02T03:04:05Z",
            starred = "2026-03-04T05:06:07Z",
            coverArt = "mf-t1_1",
            musicBrainzId = "mbid-t",
            replayGain = ReplayGainDto(trackGain = -6.5, albumGain = -7.0, trackPeak = 0.98, albumPeak = 1.0)
        )

        val track = mapper.song("s1", dto).track

        assertEquals("s1", track.serverId)
        assertEquals("t1", track.id)
        assertEquals("al1", track.albumId)
        assertEquals("Café Nuit", track.title)
        assertEquals("cafe nuit", track.titleNorm)
        assertEquals("Cafe Nuit", track.sortTitle)
        assertEquals("Zoé Nova", track.displayArtist)
        assertEquals("zoe nova", track.displayArtistNorm)
        assertEquals(3, track.trackNumber)
        assertEquals(2, track.discNumber)
        assertEquals(2019, track.year)
        assertEquals("Pop", track.genre)
        assertEquals(215_000L, track.durationMs)
        assertEquals(320, track.bitRate)
        assertEquals("mp3", track.suffix)
        assertEquals("audio/mpeg", track.contentType)
        assertEquals(8_600_000L, track.sizeBytes)
        assertEquals(4, track.playCount)
        assertEquals(millis("2026-11-20T18:04:05.9Z"), track.playedAt)
        assertEquals(millis("2026-03-04T05:06:07Z"), track.starredAt)
        assertEquals("mf-t1_1", track.coverArtId)
        assertEquals(-6.5, track.replayGainTrackDb)
        assertEquals(-7.0, track.replayGainAlbumDb)
        assertEquals(0.98, track.replayGainTrackPeak)
        assertEquals(1.0, track.replayGainAlbumPeak)
        assertEquals("mbid-t", track.musicBrainzId)
        assertEquals(millis("2026-01-02T03:04:05Z"), track.createdAt)
        assertEquals(9_000L, track.fetchedAt)
    }

    @Test
    fun `a bare song maps to nulls and an empty artist`() {
        val track = mapper.song("s1", SongDto(id = "t2", title = "Bare")).track

        assertNull(track.albumId)
        assertEquals("", track.displayArtist)
        assertNull(track.starredAt)
        assertNull(track.replayGainTrackDb)
        assertNull(track.bitRate)
        assertEquals(0L, track.durationMs)
    }

    @Test
    fun `a song maps artists and album artists with their roles`() {
        val mapped = mapper.song(
            "s1",
            SongDto(
                id = "t1",
                artists = listOf(ArtistRefDto("r1", "A"), ArtistRefDto("r2", "B")),
                albumArtists = listOf(ArtistRefDto("r3", "C")),
                genres = listOf(GenreRefDto("Pop"))
            )
        )

        assertEquals(
            listOf(
                TrackArtistEntity("s1", "t1", "r1", "ARTIST", 0),
                TrackArtistEntity("s1", "t1", "r2", "ARTIST", 1),
                TrackArtistEntity("s1", "t1", "r3", "ALBUM_ARTIST", 0)
            ),
            mapped.artists
        )
        assertEquals(listOf(GenreEntity("s1", "Pop")), mapped.genres)
        assertEquals(listOf(TrackGenreEntity("s1", "t1", "Pop")), mapped.trackGenres)
    }

    @Test
    fun `a song without artists falls back to artistId and genre`() {
        val mapped = mapper.song("s1", SongDto(id = "t1", artistId = "r7", genre = "Folk"))

        assertEquals(listOf(TrackArtistEntity("s1", "t1", "r7", "ARTIST", 0)), mapped.artists)
        assertEquals(listOf(TrackGenreEntity("s1", "t1", "Folk")), mapped.trackGenres)
    }

    @Test
    fun `a playlist maps its columns`() {
        val playlist = mapper.playlist(
            "s1",
            PlaylistDto(
                id = "p1",
                name = "Été",
                owner = "demo",
                public = true,
                songCount = 12,
                duration = 3_000,
                changed = "2026-05-06T07:08:09.123456789Z",
                coverArt = "pl-p1_1"
            )
        )

        assertEquals("s1", playlist.serverId)
        assertEquals("p1", playlist.id)
        assertEquals("Été", playlist.name)
        assertEquals("demo", playlist.ownerName)
        assertEquals(true, playlist.isPublic)
        assertEquals(12, playlist.songCount)
        assertEquals(3_000_000L, playlist.durationMs)
        assertEquals(millis("2026-05-06T07:08:09.123Z"), playlist.changedAt)
        assertEquals("pl-p1_1", playlist.coverArtId)
        assertEquals(9_000L, playlist.fetchedAt)
    }

    @Test
    fun `a bare playlist maps to nulls`() {
        val playlist = mapper.playlist("s1", PlaylistDto(id = "p2", name = "Bare"))

        assertNull(playlist.ownerName)
        assertNull(playlist.changedAt)
        assertNull(playlist.coverArtId)
    }

    @Test
    fun `an artist maps its columns with roles joined by commas`() {
        val artist = mapper.artist(
            "s1",
            ArtistDto(
                id = "r1",
                name = "Zoé Nova",
                sortName = "Nova, Zoe",
                albumCount = 3,
                starred = "2026-03-04T05:06:07Z",
                coverArt = "ar-r1_1",
                musicBrainzId = "mbid-r",
                roles = listOf("artist", "albumartist")
            )
        )

        assertEquals("zoe nova", artist.nameNorm)
        assertEquals("Nova, Zoe", artist.sortName)
        assertEquals(3, artist.albumCount)
        assertEquals(millis("2026-03-04T05:06:07Z"), artist.starredAt)
        assertEquals("ar-r1_1", artist.coverArtId)
        assertEquals("mbid-r", artist.musicBrainzId)
        assertEquals("artist,albumartist", artist.roles)
        assertEquals(9_000L, artist.fetchedAt)
    }

    @Test
    fun `a bare artist maps to no starred time and empty roles`() {
        val artist = mapper.artist("s1", ArtistDto(id = "r2", name = "Bare"))

        assertNull(artist.starredAt)
        assertEquals("", artist.roles)
    }

    @Test
    fun `no entity has a column for path, comment or artist image url`() {
        val forbidden = listOf("path", "comment", "artistimageurl", "artist_image_url")
        listOf(AlbumEntity::class, TrackEntity::class, PlaylistEntity::class, ArtistEntity::class).forEach { type ->
            type.java.declaredFields.forEach { field ->
                val names = listOfNotNull(field.name, field.getAnnotation(ColumnInfo::class.java)?.name)
                names.forEach { name ->
                    assertFalse(forbidden.any { name.lowercase().contains(it) }, "${type.simpleName}.$name")
                }
            }
        }
    }

    @Test
    fun `an extreme date maps to null instead of throwing`() {
        val album = mapper.album("s1", AlbumDto(id = "a", played = "+999999999-12-31T23:59:59Z")).album

        assertNull(album.playedAt)
    }

    @Test
    fun `a date with an offset is converted to the same instant`() {
        val album = mapper.album("s1", AlbumDto(id = "a", created = "2026-01-01T02:00:00+02:00")).album

        assertEquals(millis("2026-01-01T00:00:00Z"), album.createdAt)
    }

    @Test
    fun `a date without a zone maps to null`() {
        assertNull(mapper.album("s1", AlbumDto(id = "a", created = "2026-01-01T02:00:00")).album.createdAt)
    }

    @Test
    fun `the epoch itself maps to null`() {
        assertNull(mapper.album("s1", AlbumDto(id = "a", created = "1970-01-01T00:00:00Z")).album.createdAt)
    }

    @Test
    fun `a play count is kept within the int range`() {
        assertEquals(Int.MAX_VALUE, mapper.album("s1", AlbumDto(id = "a", playCount = Long.MAX_VALUE)).album.playCount)
        assertEquals(0, mapper.song("s1", SongDto(id = "t", playCount = -5)).track.playCount)
    }

    @Test
    fun `duplicate artist ids are linked once`() {
        val mapped = mapper.album(
            "s1",
            AlbumDto(id = "al1", artists = listOf(ArtistRefDto("r1", "A"), ArtistRefDto("r1", "A")))
        )

        assertEquals(listOf(AlbumArtistEntity("s1", "al1", "r1", "ALBUM_ARTIST", 0)), mapped.artists)
    }

    @Test
    fun `an artists list with only null or blank ids falls back to artistId`() {
        val mapped = mapper.album(
            "s1",
            AlbumDto(id = "al1", artistId = "r9", artists = listOf(ArtistRefDto(null, "A"), ArtistRefDto(" ", "B")))
        )

        assertEquals(listOf(AlbumArtistEntity("s1", "al1", "r9", "ALBUM_ARTIST", 0)), mapped.artists)
    }

    @Test
    fun `song album artists do not fall back to artistId`() {
        val mapped = mapper.song("s1", SongDto(id = "t1", artistId = "r7"))

        assertEquals(listOf(TrackArtistEntity("s1", "t1", "r7", "ARTIST", 0)), mapped.artists)
    }
}
