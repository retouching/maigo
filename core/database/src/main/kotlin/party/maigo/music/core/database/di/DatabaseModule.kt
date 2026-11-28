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
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.dao.ServerDao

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
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }

    /** Never inject `MaigoDatabase` directly: it is rebuilt after a reset. DAOs go through the holder. */
    @Provides
    @Singleton
    fun provideServerDao(holder: MaigoDatabaseHolder): ServerDao = HolderServerDao(holder)
}
