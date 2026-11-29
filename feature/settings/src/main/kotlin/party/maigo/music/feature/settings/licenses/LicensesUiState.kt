package party.maigo.music.feature.settings.licenses

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.feature.settings.R

/** A text that is either already known ([Plain], from the report or an asset) or a resource ([Res]). */
@Immutable
sealed interface UiText {
    @Immutable
    data class Plain(val text: String) : UiText

    @Immutable
    data class Res(@param:StringRes val res: Int) : UiText
}

/** The groups of the licenses screen after the libraries, with their header icon. */
enum class NoticeGroup(@param:StringRes val titleRes: Int) {
    Fonts(R.string.settings_fonts),
    Icons(R.string.settings_icons),
    ServerLogos(R.string.settings_server_logos);

    val icon: ImageVector
        get() = when (this) {
            Fonts -> MaigoIcons.FileText
            Icons -> MaigoIcons.Image
            ServerLogos -> MaigoIcons.Server
        }
}

/**
 * A bundled work that is not a library: a font (SIL OFL), the Lucide icons (ISC) or a server logo (the trademark of
 * its project; the Gonic logo carries the CC BY 4.0 credit of the Go gopher it is drawn from). Its text is an asset
 * ([asset]) or a resource ([textRes]).
 */
@Immutable
data class Notice(
    val id: String,
    val group: NoticeGroup,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    val asset: String? = null,
    @param:StringRes val textRes: Int? = null
)

object Notices {
    val all: ImmutableList<Notice> by lazy {
        persistentListOf(
            Notice(
                LicenseIds.SORA,
                NoticeGroup.Fonts,
                R.string.settings_name_sora,
                R.string.settings_license_ofl,
                asset = LicenseCatalog.SORA_TEXT
            ),
            Notice(
                LicenseIds.OUTFIT,
                NoticeGroup.Fonts,
                R.string.settings_name_outfit,
                R.string.settings_license_ofl,
                asset = LicenseCatalog.OUTFIT_TEXT
            ),
            Notice(
                LicenseIds.LUCIDE,
                NoticeGroup.Icons,
                R.string.settings_name_lucide,
                R.string.settings_license_isc,
                asset = LicenseCatalog.LUCIDE_TEXT
            ),
            Notice(
                LicenseIds.NAVIDROME,
                NoticeGroup.ServerLogos,
                R.string.settings_name_navidrome,
                R.string.settings_logo_trademark,
                textRes = R.string.settings_logo_navidrome_text
            ),
            Notice(
                LicenseIds.SUBSONIC,
                NoticeGroup.ServerLogos,
                R.string.settings_name_subsonic,
                R.string.settings_logo_trademark,
                textRes = R.string.settings_logo_subsonic_text
            ),
            Notice(
                LicenseIds.GONIC,
                NoticeGroup.ServerLogos,
                R.string.settings_name_gonic,
                R.string.settings_logo_gonic_credit,
                textRes = R.string.settings_logo_gonic_text
            )
        )
    }

    fun of(id: String): Notice? = all.firstOrNull { it.id == id }
}

/** One library row: its name and the names of its licenses (« Apache License 2.0 »). */
@Immutable
data class LibraryRowUi(val id: String, val name: String, val licenses: String)

/** The licenses list: [libraries] is null until the report is read (an unreadable report gives an empty list). */
@Immutable
data class LicensesUiState(val libraries: ImmutableList<LibraryRowUi>? = null)

/** The full text of one license entry: [title], [subtitle] (coordinates or license name) and [body] paragraphs. */
@Immutable
data class LicenseTextUiState(
    val loading: Boolean = true,
    val title: UiText? = null,
    val subtitle: UiText? = null,
    val body: ImmutableList<UiText> = persistentListOf()
)
