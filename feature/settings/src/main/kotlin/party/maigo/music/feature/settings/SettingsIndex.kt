package party.maigo.music.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.icon.MaigoIcons

/** The sections of the settings page, in page order, with the icon of their jump button. */
enum class SettingsSection(@param:StringRes val titleRes: Int) {
    Server(R.string.settings_server),
    Storage(R.string.settings_storage),
    About(R.string.settings_about);

    val icon: ImageVector
        get() = when (this) {
            Server -> MaigoIcons.Server
            Storage -> MaigoIcons.HardDrive
            About -> MaigoIcons.Info
        }
}

/** The id of each settings row: what the search returns and what [SettingsDestination.focus] carries. */
object SettingIds {
    const val ADDRESS = "address"
    const val TYPE_VERSION = "type-version"
    const val USER = "user"
    const val SIGN_OUT = "sign-out"
    const val COVERS = "covers"
    const val DATA = "data"
    const val TOTAL = "total"
    const val CLEAR_CACHE = "clear-cache"
    const val VERSION = "version"
    const val LICENSE = "license"
    const val OPEN_SOURCE_LICENSES = "open-source-licenses"
    const val SOURCE_CODE = "source-code"
}

/** One searchable settings row: its [id], its label, its [section] and its icon. */
@Immutable
data class SettingEntry(
    val id: String,
    @param:StringRes val labelRes: Int,
    val section: SettingsSection,
    val icon: ImageVector
)

/** Every row of the settings page, in page order: the settings search looks through their labels. */
object SettingsIndex {
    val entries: ImmutableList<SettingEntry> by lazy {
        persistentListOf(
            SettingEntry(SettingIds.ADDRESS, R.string.settings_address, SettingsSection.Server, MaigoIcons.Globe),
            SettingEntry(
                SettingIds.TYPE_VERSION,
                R.string.settings_type_version,
                SettingsSection.Server,
                MaigoIcons.Server
            ),
            SettingEntry(SettingIds.USER, R.string.settings_user, SettingsSection.Server, MaigoIcons.User),
            SettingEntry(SettingIds.SIGN_OUT, R.string.settings_sign_out, SettingsSection.Server, MaigoIcons.LogOut),
            SettingEntry(SettingIds.COVERS, R.string.settings_covers, SettingsSection.Storage, MaigoIcons.Image),
            SettingEntry(SettingIds.DATA, R.string.settings_data, SettingsSection.Storage, MaigoIcons.Database),
            SettingEntry(SettingIds.TOTAL, R.string.settings_total, SettingsSection.Storage, MaigoIcons.HardDrive),
            SettingEntry(
                SettingIds.CLEAR_CACHE,
                R.string.settings_clear_cache,
                SettingsSection.Storage,
                MaigoIcons.Trash
            ),
            SettingEntry(SettingIds.VERSION, R.string.settings_version, SettingsSection.About, MaigoIcons.Tag),
            SettingEntry(SettingIds.LICENSE, R.string.settings_license, SettingsSection.About, MaigoIcons.Scale),
            SettingEntry(
                SettingIds.OPEN_SOURCE_LICENSES,
                R.string.settings_open_source_licenses,
                SettingsSection.About,
                MaigoIcons.FileText
            ),
            SettingEntry(
                SettingIds.SOURCE_CODE,
                R.string.settings_source_code,
                SettingsSection.About,
                MaigoIcons.Code
            )
        )
    }

    /** The section of the row [id], or null for an unknown id. */
    fun sectionOf(id: String): SettingsSection? = entries.firstOrNull { it.id == id }?.section
}
