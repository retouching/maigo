package party.maigo.music.feature.settings.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoHighlightedText
import party.maigo.music.core.designsystem.component.MaigoIconButton
import party.maigo.music.core.designsystem.component.MaigoSearchField
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.feature.settings.R
import party.maigo.music.feature.settings.SettingsIndex

/**
 * The settings search (validated mockups 9.4, 9.4b, 9.5), shown without the bottom bar: the back arrow and a full
 * width field with its cross, focused at once so the keyboard opens. An empty field shows nothing else. Each result
 * gives the row's label, the found part in `primary`, and its section under it; a tap calls [onOpenSetting] with the
 * row id, after hiding the keyboard. A query that finds nothing shows « No setting found » alone.
 */
@Composable
fun SettingsSearchScreen(
    state: SettingsSearchUiState,
    onAction: (SettingsSearchAction) -> Unit,
    onBack: () -> Unit,
    onOpenSetting: (String) -> Unit,
    fieldState: TextFieldState = rememberTextFieldState()
) {
    val sizes = MaigoTheme.sizes
    val focus = remember { FocusRequester() }
    val currentOnAction by rememberUpdatedState(onAction)
    val keyboard = LocalSoftwareKeyboardController.current
    SearchableSettings(onAction)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }.collect { currentOnAction(SettingsSearchAction.QueryChanged(it)) }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = sizes.settingsSearchBarStart,
                end = sizes.settingsSearchBarEnd,
                top = sizes.settingsSearchBarTop,
                bottom = sizes.settingsSearchBarBottom
            ),
            horizontalArrangement = Arrangement.spacedBy(sizes.settingsSearchBarGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MaigoIconButton(
                imageVector = MaigoIcons.ArrowLeft,
                contentDescription = stringResource(DesignR.string.maigo_back),
                onClick = onBack,
                iconSize = sizes.topBarIcon,
                tint = MaigoTheme.colors.text
            )
            MaigoSearchField(
                state = fieldState,
                placeholder = stringResource(R.string.settings_search),
                onSearch = {},
                modifier = Modifier.weight(1f),
                focusRequester = focus
            )
        }
        if (state.noResult) {
            MaigoEmptyState(
                icon = MaigoIcons.Search,
                title = stringResource(R.string.settings_no_result),
                modifier = Modifier.padding(top = sizes.settingsSearchEmptyTop).testTag(SettingsSearchTags.EMPTY)
            )
        } else {
            Results(state.results, state.query) { id ->
                // The page under the search must not open with the keyboard still up.
                keyboard?.hide()
                onOpenSetting(id)
            }
        }
    }
}

/** Sends the searchable rows in the current language; recomposed only when the configuration changes. */
@Composable
private fun SearchableSettings(onAction: (SettingsSearchAction) -> Unit) {
    val settings = SettingsIndex.entries.map { entry ->
        SearchableSetting(entry.id, stringResource(entry.labelRes), stringResource(entry.section.titleRes), entry.icon)
    }.toImmutableList()
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(settings) { currentOnAction(SettingsSearchAction.SettingsChanged(settings)) }
}

@Composable
private fun Results(results: ImmutableList<SearchableSetting>, query: String, onOpenSetting: (String) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().testTag(SettingsSearchTags.RESULTS)) {
        items(results, key = { it.id }, contentType = { "result" }) { result ->
            ResultRow(result, query) { onOpenSetting(result.id) }
        }
    }
}

@Composable
private fun ResultRow(result: SearchableSetting, query: String, onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.searchResultMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(SettingsSearchTags.result(result.id))
            .padding(
                start = sizes.screenHorizontalPadding - (sizes.searchResultIconBox - sizes.rowIcon) / 2,
                end = sizes.screenHorizontalPadding
            ),
        horizontalArrangement = Arrangement.spacedBy(sizes.trackGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(sizes.searchResultIconBox), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = result.icon,
                contentDescription = null,
                modifier = Modifier.size(sizes.rowIcon),
                tint = colors.textSecondary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            MaigoHighlightedText(
                text = result.label,
                query = query,
                style = MaigoTheme.typography.listTitle,
                color = colors.text
            )
            BasicText(
                text = result.section,
                style = MaigoTheme.typography.bodySmall.copy(color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = sizes.accountLineTop)
            )
        }
    }
}
