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
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.di.DatabaseModule

/**
 * Replaces the encrypted on-disk database with an in-memory one, so each test starts from an empty store.
 * The holder points at a scratch path, so a reset triggered by a test cannot delete the real database file.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabaseHolder(@ApplicationContext context: Context): MaigoDatabaseHolder = MaigoDatabaseHolder(
        databaseFile = File(context.cacheDir, "test-${MaigoDatabase.FILE_NAME}")
    ) {
        Room.inMemoryDatabaseBuilder(context, MaigoDatabase::class.java).build()
    }

    @Provides
    @Singleton
    fun provideServerDao(holder: MaigoDatabaseHolder): ServerDao = HolderServerDao(holder)
}
