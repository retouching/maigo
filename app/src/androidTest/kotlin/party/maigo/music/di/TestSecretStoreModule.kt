package party.maigo.music.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretRedactor
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.security.AndroidAppLogger
import party.maigo.music.core.security.KeystoreSecretCipher
import party.maigo.music.core.security.SecretCipher
import party.maigo.music.core.security.di.SecurityModule
import party.maigo.music.core.testing.FakeSecretStore

/** Keeps the secrets in memory instead of the Keystore-encrypted file. The other bindings are unchanged. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SecurityModule::class])
object TestSecretStoreModule {
    @Provides
    @Singleton
    fun provideSecretRedactor(): SecretRedactor = SecretRedactor()

    @Provides
    @Singleton
    fun provideAppLogger(redactor: SecretRedactor): AppLogger = AndroidAppLogger(redactor)

    @Provides
    @Singleton
    fun provideSecretCipher(): SecretCipher = KeystoreSecretCipher()

    @Provides
    @Singleton
    fun provideSecretStore(): SecretStore = FakeSecretStore()
}
