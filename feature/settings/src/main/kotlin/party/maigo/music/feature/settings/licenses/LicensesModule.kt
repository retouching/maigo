package party.maigo.music.feature.settings.licenses

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the licenses screens to the bundled report and texts. */
@Module
@InstallIn(SingletonComponent::class)
interface LicensesModule {
    @Binds
    fun licenseSource(catalog: LicenseCatalog): LicenseSource
}
