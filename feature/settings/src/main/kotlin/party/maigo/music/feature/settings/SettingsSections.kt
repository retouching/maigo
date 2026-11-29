package party.maigo.music.feature.settings

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoAccountHeader
import party.maigo.music.core.designsystem.component.MaigoBrandLogo
import party.maigo.music.core.designsystem.component.MaigoSettingsCard
import party.maigo.music.core.designsystem.component.MaigoSettingsGroupHeader
import party.maigo.music.core.designsystem.component.MaigoSettingsRow
import party.maigo.music.core.designsystem.component.MaigoSettingsTrailing
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.settings.ServerBrand

@Composable
internal fun SectionTitle(section: SettingsSection, first: Boolean) {
    val sizes = MaigoTheme.sizes
    BasicText(
        text = stringResource(section.titleRes),
        style = MaigoTheme.typography.displaySmall.copy(color = MaigoTheme.colors.text),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = if (first) sizes.pageTitleTop else sizes.settingsSectionTop,
                bottom = sizes.pageTitleBottom
            )
            .semantics { heading() }
    )
}

@Composable
internal fun AccountHeader(server: SettingsServerUi) {
    MaigoAccountHeader(
        name = server.name,
        line = server.line,
        mark = { BrandMark(server.brand) }
    )
}

/** The server type's logo, unmodified, in the 32dp mark slot; the generic server icon for an unknown type. */
@Composable
private fun BrandMark(brand: ServerBrand) {
    val size = MaigoTheme.sizes.brandMarkMax
    when (brand) {
        ServerBrand.Navidrome -> Image(
            painter = painterResource(R.drawable.settings_logo_navidrome),
            contentDescription = null,
            modifier = Modifier.size(size).testTag(SettingsTags.NAVIDROME)
        )
        ServerBrand.Subsonic -> MaigoBrandLogo(
            R.drawable.settings_logo_subsonic,
            Modifier.testTag(SettingsTags.SUBSONIC)
        )
        ServerBrand.Gonic -> MaigoBrandLogo(R.drawable.settings_logo_gonic, Modifier.testTag(SettingsTags.GONIC))
        ServerBrand.Unknown -> Image(
            imageVector = MaigoIcons.Server,
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.topBarIcon).testTag(SettingsTags.UNKNOWN),
            colorFilter = ColorFilter.tint(MaigoTheme.colors.textSecondary)
        )
    }
}

@Composable
internal fun ConnectionGroup(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val server = state.server
    val focusKey = state.focusKey
    Column {
        MaigoSettingsGroupHeader(MaigoIcons.Server, stringResource(R.string.settings_connection))
        MaigoSettingsCard {
            if (server != null && server.address.isNotBlank()) {
                MaigoSettingsRow(
                    icon = MaigoIcons.Globe,
                    label = stringResource(R.string.settings_address),
                    supporting = server.address,
                    highlighted = state.focus == SettingIds.ADDRESS,
                    highlightKey = focusKey,
                    modifier = Modifier.testTag(SettingsTags.row(SettingIds.ADDRESS))
                )
            }
            if (server != null && server.typeAndVersion.isNotBlank()) {
                MaigoSettingsRow(
                    icon = MaigoIcons.Server,
                    label = stringResource(R.string.settings_type_version),
                    supporting = server.typeAndVersion,
                    highlighted = state.focus == SettingIds.TYPE_VERSION,
                    highlightKey = focusKey,
                    modifier = Modifier.testTag(SettingsTags.row(SettingIds.TYPE_VERSION))
                )
            }
            if (server != null && server.username.isNotBlank()) {
                MaigoSettingsRow(
                    icon = MaigoIcons.User,
                    label = stringResource(R.string.settings_user),
                    value = server.username,
                    highlighted = state.focus == SettingIds.USER,
                    highlightKey = focusKey,
                    modifier = Modifier.testTag(SettingsTags.row(SettingIds.USER))
                )
            }
            MaigoSettingsRow(
                icon = MaigoIcons.LogOut,
                label = stringResource(R.string.settings_sign_out),
                destructiveDescription = stringResource(R.string.settings_destructive),
                highlighted = state.focus == SettingIds.SIGN_OUT,
                highlightKey = focusKey,
                onClick = if (server != null && !state.signingOut) {
                    { onAction(SettingsAction.RequestSignOut) }
                } else {
                    null
                },
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.SIGN_OUT))
            )
        }
    }
}

@Composable
internal fun CacheGroup(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val sizes = MaigoTheme.sizes
    val context = LocalContext.current
    val storage = state.storage
    val covers =
        remember(storage.coversBytes) { storage.coversBytes?.let { Formatter.formatShortFileSize(context, it) } }
    val data = remember(storage.dataBytes) { storage.dataBytes?.let { Formatter.formatShortFileSize(context, it) } }
    val total = remember(storage.totalBytes) { storage.totalBytes?.let { Formatter.formatShortFileSize(context, it) } }
    Column {
        MaigoSettingsGroupHeader(MaigoIcons.HardDrive, stringResource(R.string.settings_cache))
        MaigoSettingsCard {
            SizeRow(SettingIds.COVERS, MaigoIcons.Image, R.string.settings_covers, covers, state, strong = false)
            SizeRow(SettingIds.DATA, MaigoIcons.Database, R.string.settings_data, data, state, strong = false)
            SizeRow(SettingIds.TOTAL, MaigoIcons.HardDrive, R.string.settings_total, total, state, strong = true)
            MaigoSettingsRow(
                icon = MaigoIcons.Trash,
                label = stringResource(R.string.settings_clear_cache),
                destructiveDescription = stringResource(R.string.settings_destructive),
                highlighted = state.focus == SettingIds.CLEAR_CACHE,
                highlightKey = state.focusKey,
                onClick = if (state.server != null && !state.clearing) {
                    { onAction(SettingsAction.RequestClearCache) }
                } else {
                    null
                },
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.CLEAR_CACHE))
            )
        }
        Note(stringResource(R.string.settings_cache_note), top = sizes.settingsNoteTop)
    }
}

@Composable
private fun SizeRow(
    id: String,
    icon: ImageVector,
    @StringRes label: Int,
    value: String?,
    state: SettingsUiState,
    strong: Boolean
) {
    MaigoSettingsRow(
        icon = icon,
        label = stringResource(label),
        value = value,
        valueStrong = strong,
        highlighted = state.focus == id,
        highlightKey = state.focusKey,
        modifier = Modifier.testTag(SettingsTags.row(id))
    )
}

@Composable
internal fun AboutLogo() {
    val sizes = MaigoTheme.sizes
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = sizes.aboutTop, bottom = sizes.aboutBottom),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(DesignR.drawable.ic_maigo),
            contentDescription = null,
            modifier = Modifier.size(sizes.aboutLogo).testTag(SettingsTags.ABOUT_LOGO)
        )
        BasicText(
            text = stringResource(R.string.settings_app_name),
            style = MaigoTheme.typography.headlineSmall.copy(color = MaigoTheme.colors.text),
            modifier = Modifier.padding(top = sizes.aboutNameTop)
        )
    }
}

@Composable
internal fun ApplicationGroup(state: SettingsUiState, onOpenLicenses: () -> Unit, onOpenSourceCode: () -> Unit) {
    val sizes = MaigoTheme.sizes
    Column {
        MaigoSettingsGroupHeader(MaigoIcons.Info, stringResource(R.string.settings_application))
        MaigoSettingsCard {
            MaigoSettingsRow(
                icon = MaigoIcons.Tag,
                label = stringResource(R.string.settings_version),
                value = stringResource(R.string.settings_version_value, state.version, state.versionCode),
                highlighted = state.focus == SettingIds.VERSION,
                highlightKey = state.focusKey,
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.VERSION))
            )
            MaigoSettingsRow(
                icon = MaigoIcons.Scale,
                label = stringResource(R.string.settings_license),
                value = stringResource(R.string.settings_license_value),
                highlighted = state.focus == SettingIds.LICENSE,
                highlightKey = state.focusKey,
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.LICENSE))
            )
            MaigoSettingsRow(
                icon = MaigoIcons.FileText,
                label = stringResource(R.string.settings_open_source_licenses),
                trailing = MaigoSettingsTrailing.Chevron,
                highlighted = state.focus == SettingIds.OPEN_SOURCE_LICENSES,
                highlightKey = state.focusKey,
                onClick = onOpenLicenses,
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.OPEN_SOURCE_LICENSES))
            )
            MaigoSettingsRow(
                icon = MaigoIcons.Code,
                label = stringResource(R.string.settings_source_code),
                trailing = MaigoSettingsTrailing.External,
                highlighted = state.focus == SettingIds.SOURCE_CODE,
                highlightKey = state.focusKey,
                onClick = onOpenSourceCode,
                modifier = Modifier.testTag(SettingsTags.row(SettingIds.SOURCE_CODE))
            )
        }
        Note(stringResource(R.string.settings_independence), top = sizes.independenceTop)
    }
}

@Composable
private fun Note(text: String, top: Dp) {
    val sizes = MaigoTheme.sizes
    BasicText(
        text = text,
        style = MaigoTheme.typography.bodySmall.copy(
            color = MaigoTheme.colors.textSecondary,
            textAlign = TextAlign.Start
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = sizes.settingsNoteStart, end = sizes.settingsNoteStart, top = top)
    )
}
