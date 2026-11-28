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
import party.maigo.music.core.database.dao.HolderCatalogDao
import party.maigo.music.core.database.dao.HolderPlaylistDao
import party.maigo.music.core.database.dao.HolderSearchDao
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.dao.HolderSyncStateDao
import party.maigo.music.core.database.dao.PlaylistDao
import party.maigo.music.core.database.dao.SearchDao
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.dao.SyncStateDao
import party.maigo.music.core.database.migrations.MIGRATION_1_2
import party.maigo.music.core.database.search.SearchIndexCallback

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
                .addMigrations(MIGRATION_1_2)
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
    fun provideSyncStateDao(holder: MaigoDatabaseHolder): SyncStateDao = HolderSyncStateDao(holder)

    @Provides
    @Singleton
    fun provideSearchDao(holder: MaigoDatabaseHolder): SearchDao = HolderSearchDao(holder)
}
