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
import party.maigo.music.core.database.PassphraseOpenHelperFactory
import party.maigo.music.core.database.dao.ServerDao

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        secretStore: SecretStore,
        dispatchers: DispatcherProvider,
        logger: AppLogger
    ): MaigoDatabase {
        val file = context.getDatabasePath(MaigoDatabase.FILE_NAME)
        val passphrase = DatabasePassphrase(secretStore, file, logger)
        return Room.databaseBuilder(context, MaigoDatabase::class.java, MaigoDatabase.FILE_NAME)
            .openHelperFactory(PassphraseOpenHelperFactory(passphrase, dispatchers))
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
    }

    @Provides
    fun provideServerDao(database: MaigoDatabase): ServerDao = database.serverDao()
}
