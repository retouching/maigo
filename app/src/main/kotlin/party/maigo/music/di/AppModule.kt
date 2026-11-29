package party.maigo.music.di

import android.os.Build
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import party.maigo.music.BuildConfig
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.ApplicationScope
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DefaultDispatcherProvider
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SystemClock

/** App-wide bindings. `SecretRedactor` comes from `SecurityModule` in `:core:security`. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideClock(): Clock = SystemClock()

    @Provides
    @Singleton
    fun provideAppInfo(): AppInfo = AppInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        androidRelease = Build.VERSION.RELEASE,
        sdkInt = Build.VERSION.SDK_INT,
        buildType = BuildConfig.BUILD_TYPE
    )

    /** The only long-lived scope of the app, for work that must outlive any screen. */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(dispatchers: DispatcherProvider): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatchers.default)
}
