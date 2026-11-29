package party.maigo.music.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import java.util.UUID
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.plus
import party.maigo.music.core.common.ApplicationScope
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.di.PreferencesModule
import party.maigo.music.core.data.library.DataStoreLibraryPreferences
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.data.library.LibraryPrefsStore
import party.maigo.music.core.data.library.libraryPrefsDataStore

/**
 * Gives each test its own preferences file. Every test builds a new Hilt component in the same process, and the
 * application scope of the earlier ones is never cancelled: two DataStores on one file would fail, and a view mode or
 * a sort chosen by one journey would leak into the next one.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [PreferencesModule::class])
object TestPreferencesModule {
    /** The folder of the preference files, in the cache dir; the journeys empty it after each test. */
    const val PREFS_DIR = "test-prefs"

    @Provides
    @Singleton
    @LibraryPrefsStore
    fun provideLibraryPrefsStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        dispatchers: DispatcherProvider
    ): DataStore<Preferences> = libraryPrefsDataStore(scope + dispatchers.io) {
        File(context.cacheDir, "$PREFS_DIR/library-${UUID.randomUUID()}.preferences_pb").also {
            it.parentFile?.mkdirs()
        }
    }

    @Provides
    @Singleton
    fun provideLibraryPreferences(@LibraryPrefsStore store: DataStore<Preferences>): LibraryPreferences =
        DataStoreLibraryPreferences(store)
}
