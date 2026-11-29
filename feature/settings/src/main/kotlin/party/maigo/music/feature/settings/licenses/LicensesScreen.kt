package party.maigo.music.feature.settings.licenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoLoadingBar
import party.maigo.music.core.designsystem.component.MaigoSettingsGroupHeader
import party.maigo.music.core.designsystem.component.MaigoSettingsRow
import party.maigo.music.core.designsystem.component.MaigoSettingsTrailing
import party.maigo.music.core.designsystem.component.MaigoTopBar
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.feature.settings.R

/**
 * The open source licenses: the back arrow, the title, then the libraries of the build report, the fonts (SIL OFL),
 * the Lucide icons (ISC) and the server logos, each a [MaigoSettingsRow] with a chevron that opens its full text
 * through [onOpen]. The libraries come in once the report is read (a thin bar meanwhile).
 */
@Composable
fun LicensesScreen(state: LicensesUiState, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val sizes = MaigoTheme.sizes
    val libraries = state.libraries
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        MaigoTopBar(onBack = onBack, modifier = Modifier.padding(horizontal = sizes.screenHorizontalPadding))
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(LicensesTags.LIST),
                contentPadding = PaddingValues(
                    start = sizes.screenHorizontalPadding,
                    end = sizes.screenHorizontalPadding,
                    bottom = sizes.screenBottomPadding
                )
            ) {
                item(key = "title", contentType = "title") {
                    Title(stringResource(R.string.settings_open_source_licenses))
                }
                if (!libraries.isNullOrEmpty()) libraryRows(libraries, onOpen)
                NoticeGroup.entries.forEach { group -> noticeRows(group, onOpen) }
            }
            if (libraries == null) MaigoLoadingBar()
        }
    }
}

@Composable
private fun Title(text: String) {
    val sizes = MaigoTheme.sizes
    BasicText(
        text = text,
        style = MaigoTheme.typography.displaySmall.copy(color = MaigoTheme.colors.text),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = sizes.pageTitleTop, bottom = sizes.pageTitleBottom)
            .semantics { heading() }
    )
}

private fun LazyListScope.libraryRows(libraries: ImmutableList<LibraryRowUi>, onOpen: (String) -> Unit) {
    item(key = "libraries-header", contentType = "group-header") {
        MaigoSettingsGroupHeader(MaigoIcons.Code, stringResource(R.string.settings_libraries))
    }
    itemsIndexed(libraries, key = { _, row -> row.id }, contentType = { _, _ -> "row" }) { index, row ->
        CardSegment(index, libraries.size) {
            MaigoSettingsRow(
                icon = MaigoIcons.Code,
                label = row.name,
                supporting = row.licenses,
                trailing = MaigoSettingsTrailing.Chevron,
                onClick = { onOpen(row.id) },
                modifier = Modifier.testTag(LicensesTags.row(row.id))
            )
        }
    }
}

private fun LazyListScope.noticeRows(group: NoticeGroup, onOpen: (String) -> Unit) {
    val notices = Notices.all.filter { it.group == group }
    item(key = "${group.name}-header", contentType = "group-header") {
        val sizes = MaigoTheme.sizes
        MaigoSettingsGroupHeader(
            group.icon,
            stringResource(group.titleRes),
            modifier = Modifier.padding(top = sizes.settingsSectionTop - sizes.pageTitleBottom)
        )
    }
    itemsIndexed(notices, key = { _, notice -> notice.id }, contentType = { _, _ -> "row" }) { index, notice ->
        CardSegment(index, notices.size) {
            MaigoSettingsRow(
                icon = group.icon,
                label = stringResource(notice.titleRes),
                supporting = stringResource(notice.subtitleRes),
                trailing = MaigoSettingsTrailing.Chevron,
                onClick = { onOpen(notice.id) },
                modifier = Modifier.testTag(LicensesTags.row(notice.id))
            )
        }
    }
}

/**
 * One row of a card split across lazy items: the card's rounded corners at the top of the first row and the bottom
 * of the last, `surface` behind, and the 1dp `divider` above every row but the first.
 */
@Composable
private fun CardSegment(index: Int, count: Int, content: @Composable () -> Unit) {
    val card = MaigoTheme.shapes.card
    val shape: Shape = when {
        count == 1 -> card
        index == 0 -> card.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)
        index == count - 1 -> card.copy(topStart = ZeroCornerSize, topEnd = ZeroCornerSize)
        else -> RectangleShape
    }
    val divider = MaigoTheme.colors.divider
    val thickness = MaigoTheme.sizes.divider
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaigoTheme.colors.surface)
            .then(
                if (index > 0) {
                    Modifier.drawBehind {
                        drawRect(divider, size = Size(size.width, thickness.toPx()))
                    }
                } else {
                    Modifier
                }
            )
    ) { content() }
}

/** The full text of one license entry, under the back arrow, its title and its subtitle. */
@Composable
fun LicenseTextScreen(state: LicenseTextUiState, onBack: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        MaigoTopBar(onBack = onBack, modifier = Modifier.padding(horizontal = sizes.screenHorizontalPadding))
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag(LicensesTags.TEXT)
                    .padding(
                        start = sizes.screenHorizontalPadding,
                        end = sizes.screenHorizontalPadding,
                        bottom = sizes.screenBottomPadding
                    )
            ) {
                state.title?.let { Title(it.resolve()) }
                state.subtitle?.let {
                    BasicText(
                        text = it.resolve(),
                        style = MaigoTheme.typography.bodySmall.copy(color = colors.textSecondary),
                        modifier = Modifier.padding(bottom = sizes.pageTitleBottom)
                    )
                }
                state.body.forEach {
                    BasicText(
                        text = it.resolve(),
                        style = MaigoTheme.typography.bodyMedium.copy(color = colors.text),
                        modifier = Modifier.padding(bottom = sizes.pageTitleBottom)
                    )
                }
            }
            if (state.loading) MaigoLoadingBar()
        }
    }
}

@Composable
private fun UiText.resolve(): String = when (this) {
    is UiText.Plain -> text
    is UiText.Res -> stringResource(res)
}
