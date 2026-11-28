package party.maigo.music.core.security.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.security.AndroidAppLogger
import party.maigo.music.core.security.FileSecretStore
import party.maigo.music.core.security.KeystoreSecretCipher
import party.maigo.music.core.security.SecretCipher

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {
    private const val SECRETS_FILE = "secrets.bin"
    private const val RELEASE_BUILD_TYPE = "release"

    @Provides
    @Singleton
    fun provideSecretRedactor(): SecretRedactor = SecretRedactor()

    @Provides
    @Singleton
    fun provideAppLogger(redactor: SecretRedactor, appInfo: AppInfo): AppLogger =
        AndroidAppLogger(redactor, verbose = appInfo.buildType != RELEASE_BUILD_TYPE)

    @Provides
    @Singleton
    fun provideSecretCipher(): SecretCipher = KeystoreSecretCipher()

    @Provides
    @Singleton
    fun provideSecretStore(
        @ApplicationContext context: Context,
        cipher: SecretCipher,
        dispatchers: DispatcherProvider,
        logger: AppLogger
    ): SecretStore = FileSecretStore(File(context.filesDir, SECRETS_FILE), cipher, dispatchers, logger)
}
