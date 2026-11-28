package party.maigo.music.core.network.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.RedactingLoggingInterceptor
import party.maigo.music.core.network.opensubsonic.OpenSubsonicProvider

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    @Binds
    @Singleton
    abstract fun bindMusicProvider(provider: OpenSubsonicProvider): MusicProvider

    companion object {
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val READ_TIMEOUT_SECONDS = 15L
        private const val CALL_TIMEOUT_SECONDS = 30L

        @Provides
        @Singleton
        fun provideJson(): Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        @Provides
        @Singleton
        fun provideOkHttpClient(logger: AppLogger, redactor: SecretRedactor): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // Redirects would resend the auth query (possibly in clear text), so a 3xx is an error.
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(RedactingLoggingInterceptor(logger, redactor))
            .build()
    }
}
