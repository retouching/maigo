package party.maigo.music.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import party.maigo.music.core.database.dao.CatalogDao
import party.maigo.music.core.database.dao.DetailDao
import party.maigo.music.core.database.dao.FavoritesDao
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.LibraryDao
import party.maigo.music.core.database.dao.OutboxDao
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.database.dao.PinDao
import party.maigo.music.core.database.dao.PlaylistDao
import party.maigo.music.core.database.dao.RecentSearchDao
import party.maigo.music.core.database.dao.SearchDao
import party.maigo.music.core.database.dao.SearchRowsDao
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.dao.StorageDao
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.OutboxEntity
import party.maigo.music.core.database.entity.PageEntryEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.RecentSearchEntity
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
        HomeListEntryEntity::class,
        PinEntity::class,
        OutboxEntity::class,
        RecentSearchEntity::class,
        PageFetchEntity::class,
        PageEntryEntity::class
    ],
    version = 3,
    exportSchema = true
)
@Suppress("TooManyFunctions") // one accessor per DAO
abstract class MaigoDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao

    abstract fun catalogDao(): CatalogDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun homeDao(): HomeDao

    abstract fun searchDao(): SearchDao

    abstract fun searchRowsDao(): SearchRowsDao

    abstract fun pinDao(): PinDao

    abstract fun outboxDao(): OutboxDao

    abstract fun recentSearchDao(): RecentSearchDao

    abstract fun pageDao(): PageDao

    abstract fun favoritesDao(): FavoritesDao

    abstract fun detailDao(): DetailDao

    abstract fun libraryDao(): LibraryDao

    abstract fun storageDao(): StorageDao

    companion object {
        const val FILE_NAME = "maigo.db"
    }
}
