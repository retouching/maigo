package party.maigo.music.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.database.DatabasePassphrase
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.PassphraseOpenHelperFactory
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
import party.maigo.music.core.database.migrations.MIGRATION_1_2
import party.maigo.music.core.database.migrations.MIGRATION_2_3
import party.maigo.music.core.database.search.SearchIndexCallback

@Suppress("TooManyFunctions") // the holder, then one provider per DAO
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabaseHolder(
        @ApplicationContext context: Context,
        secretStore: SecretStore,
        dispatchers: DispatcherProvider,
        logger: AppLogger
    ): MaigoDatabaseHolder {
        val file = context.getDatabasePath(MaigoDatabase.FILE_NAME)
        val factory = PassphraseOpenHelperFactory(DatabasePassphrase(secretStore, file, logger), dispatchers)
        return MaigoDatabaseHolder(file) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, MaigoDatabase.FILE_NAME)
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(SearchIndexCallback(logger))
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }

    /** Never inject `MaigoDatabase` directly: it is rebuilt after a reset. DAOs go through the holder. */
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
