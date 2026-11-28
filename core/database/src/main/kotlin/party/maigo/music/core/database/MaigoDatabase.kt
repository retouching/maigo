package party.maigo.music.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import party.maigo.music.core.database.dao.CatalogDao
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.PlaylistDao
import party.maigo.music.core.database.dao.SearchDao
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

@Database(
    entities = [
        ServerEntity::class,
        ArtistEntity::class,
        AlbumEntity::class,
        TrackEntity::class,
        TrackArtistEntity::class,
        AlbumArtistEntity::class,
        GenreEntity::class,
        TrackGenreEntity::class,
        AlbumGenreEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        HomeListEntity::class,
        HomeListEntryEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class MaigoDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao

    abstract fun catalogDao(): CatalogDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun homeDao(): HomeDao

    abstract fun searchDao(): SearchDao

    companion object {
        const val FILE_NAME = "maigo.db"
    }
}
