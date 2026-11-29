package party.maigo.music.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.plus
import party.maigo.music.core.common.ApplicationScope
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.library.DataStoreLibraryPreferences
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.library.LibraryPrefsStore
import party.maigo.music.core.data.library.libraryPrefsDataStore

/** The DataStore preferences. One DataStore per file and process: each is a singleton. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesModule {
    @Binds
    @Singleton
    abstract fun bindLibraryPreferences(preferences: DataStoreLibraryPreferences): LibraryPreferences

    companion object {
        @Provides
        @Singleton
        @LibraryPrefsStore
        fun provideLibraryPrefsStore(
            @ApplicationContext context: Context,
            @ApplicationScope scope: CoroutineScope,
            dispatchers: DispatcherProvider
        ): DataStore<Preferences> = libraryPrefsDataStore(scope + dispatchers.io) {
            context.preferencesDataStoreFile(LIBRARY_PREFS)
        }

        private const val LIBRARY_PREFS = "library_prefs"
    }
}
