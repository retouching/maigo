package party.maigo.music.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import javax.inject.Singleton
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.dao.CatalogDao
import party.maigo.music.core.database.dao.DetailDao
import party.maigo.music.core.database.dao.FavoritesDao
import party.maigo.music.core.database.dao.HolderCatalogDao
import party.maigo.music.core.database.dao.HolderDetailDao
import party.maigo.music.core.database.dao.HolderFavoritesDao
import party.maigo.music.core.database.dao.HolderHomeDao
import party.maigo.music.core.database.dao.HolderLibraryDao
import party.maigo.music.core.database.dao.HolderOutboxDao
import party.maigo.music.core.database.dao.HolderPageDao
import party.maigo.music.core.database.dao.HolderPinDao
import party.maigo.music.core.database.dao.HolderPlaylistDao
import party.maigo.music.core.database.dao.HolderRecentSearchDao
import party.maigo.music.core.database.dao.HolderSearchDao
import party.maigo.music.core.database.dao.HolderSearchRowsDao
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.dao.HolderStorageDao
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
import party.maigo.music.core.database.di.DatabaseModule
import party.maigo.music.core.database.search.SearchIndexCallback

/**
 * Replaces the encrypted on-disk database with an in-memory one, so each test starts from an empty store.
 * The holder points at a scratch path, so a reset triggered by a test cannot delete the real database file.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {
    private val TEST_PASSPHRASE = "test-passphrase".toByteArray()

    @Provides
    @Singleton
    fun provideDatabaseHolder(@ApplicationContext context: Context, logger: AppLogger): MaigoDatabaseHolder =
        MaigoDatabaseHolder(databaseFile = File(context.cacheDir, "test-${MaigoDatabase.FILE_NAME}")) {
            // The search index needs FTS5, which the system SQLite lacks: the in-memory database opens through
            // SQLCipher like the real one. The callback builds the index, as in production.
            System.loadLibrary("sqlcipher")
            Room.inMemoryDatabaseBuilder(context, MaigoDatabase::class.java)
                .openHelperFactory(SupportOpenHelperFactory(TEST_PASSPHRASE))
                .addCallback(SearchIndexCallback(logger))
                .build()
        }

    @Provides
    @Singleton
    fun provideServerDao(holder: MaigoDatabaseHolder): ServerDao = HolderServerDao(holder)

    @Provides
    @Singleton
    fun provideCatalogDao(holder: MaigoDatabaseHolder): CatalogDao = HolderCatalogDao(holder)

    @Provides
    @Singleton
    fun providePlaylistDao(holder: MaigoDatabaseHolder): PlaylistDao = HolderPlaylistDao(holder)

    @Provides
    @Singleton
    fun provideHomeDao(holder: MaigoDatabaseHolder): HomeDao = HolderHomeDao(holder)

    @Provides
    @Singleton
    fun provideSearchDao(holder: MaigoDatabaseHolder): SearchDao = HolderSearchDao(holder)

    @Provides
    @Singleton
    fun provideSearchRowsDao(holder: MaigoDatabaseHolder): SearchRowsDao = HolderSearchRowsDao(holder)

    @Provides
    @Singleton
    fun providePinDao(holder: MaigoDatabaseHolder): PinDao = HolderPinDao(holder)

    @Provides
    @Singleton
    fun provideOutboxDao(holder: MaigoDatabaseHolder): OutboxDao = HolderOutboxDao(holder)

    @Provides
    @Singleton
    fun provideRecentSearchDao(holder: MaigoDatabaseHolder): RecentSearchDao = HolderRecentSearchDao(holder)

    @Provides
    @Singleton
    fun providePageDao(holder: MaigoDatabaseHolder): PageDao = HolderPageDao(holder)

    @Provides
    @Singleton
    fun provideFavoritesDao(holder: MaigoDatabaseHolder): FavoritesDao = HolderFavoritesDao(holder)

    @Provides
    @Singleton
    fun provideDetailDao(holder: MaigoDatabaseHolder): DetailDao = HolderDetailDao(holder)

    @Provides
    @Singleton
    fun provideLibraryDao(holder: MaigoDatabaseHolder): LibraryDao = HolderLibraryDao(holder)

    @Provides
    @Singleton
    fun provideStorageDao(holder: MaigoDatabaseHolder): StorageDao = HolderStorageDao(holder)
}
