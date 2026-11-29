package party.maigo.music.core.database

import androidx.room.Room
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackEntity

/** Invented catalog rows shared by the DAO tests of schema 3. */
internal object TestRows {
    fun inMemoryDatabase(): MaigoDatabase =
        Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    fun album(server: String, id: String, starred: Long? = null) = AlbumEntity(
        serverId = server, id = id, name = "Album $id", nameNorm = "album $id", sortName = null,
        displayArtist = "Artist", displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1,
        durationMs = 1000, playCount = 0, playedAt = null, createdAt = 1, starredAt = starred, coverArtId = null,
        musicBrainzId = null, isCompilation = false, fetchedAt = 1
    )

    fun artist(server: String, id: String, starred: Long? = null) = ArtistEntity(
        serverId = server, id = id, name = "Artist $id", nameNorm = "artist $id", sortName = null, albumCount = 1,
        starredAt = starred, coverArtId = null, musicBrainzId = null, roles = "albumartist", fetchedAt = 1
    )

    fun track(server: String, id: String, starred: Long? = null) = TrackEntity(
        serverId = server, id = id, albumId = "al", title = "Track $id", titleNorm = "track $id", sortTitle = null,
        displayArtist = "Artist", displayArtistNorm = "artist", trackNumber = 1, discNumber = null, year = null,
        genre = null, durationMs = 1000, bitRate = 320, suffix = "mp3", contentType = "audio/mpeg", sizeBytes = 10,
        playCount = 0, playedAt = null, starredAt = starred, coverArtId = null, replayGainTrackDb = null,
        replayGainAlbumDb = null, replayGainTrackPeak = null, replayGainAlbumPeak = null, musicBrainzId = null,
        createdAt = 1, fetchedAt = 1
    )
}
