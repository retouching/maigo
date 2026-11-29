package party.maigo.music.feature.settings

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import party.maigo.music.core.designsystem.component.MaigoDialog
import party.maigo.music.core.designsystem.component.MaigoJumpItem
import party.maigo.music.core.designsystem.component.MaigoJumpRow
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.component.MaigoTopBar
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Test tags of the settings page. */
object SettingsTags {
    const val LIST = "settings_list"
    const val ERROR = "settings_error"
    const val NAVIDROME = "settings_mark_navidrome"
    const val SUBSONIC = "settings_mark_subsonic"
    const val GONIC = "settings_mark_gonic"
    const val UNKNOWN = "settings_mark_unknown"
    const val ABOUT_LOGO = "settings_about_logo"

    fun row(id: String): String = "settings_row_$id"
}

/** The items of the page, in order: each belongs to a [section]; [key] is its lazy key. */
internal enum class SettingsItem(val key: String, val section: SettingsSection, val contentType: String) {
    ServerTitle("server-title", SettingsSection.Server, "title"),
    Account("server-account", SettingsSection.Server, "account"),
    Connection("server-connection", SettingsSection.Server, "group"),
    StorageTitle("storage-title", SettingsSection.Storage, "title"),
    Cache("storage-cache", SettingsSection.Storage, "group"),
    AboutTitle("about-title", SettingsSection.About, "title"),
    AboutLogo("about-logo", SettingsSection.About, "about-logo"),
    Application("about-app", SettingsSection.About, "group");

    companion object {
        /** The page without the account header while no server is known. */
        fun of(hasServer: Boolean): ImmutableList<SettingsItem> =
            entries.filter { hasServer || it != Account }.toImmutableList()

        /** The item holding the row [id]: its group card. */
        fun holding(id: String): SettingsItem? = when (SettingsIndex.sectionOf(id)) {
            SettingsSection.Server -> Connection
            SettingsSection.Storage -> Cache
            SettingsSection.About -> Application
            null -> null
        }

        fun titleOf(section: SettingsSection): SettingsItem = when (section) {
            SettingsSection.Server -> ServerTitle
            SettingsSection.Storage -> StorageTitle
            SettingsSection.About -> AboutTitle
        }
    }
}

/**
 * The settings page (validated mockups 9.1 to 9.3, 9.4c, 9.6, 9.7): the back arrow, the jump row fixed at the top
 * (the visible section lit; a tap scrolls to its title, without animation when animations are off) with the
 * magnifier, then one list of the Server, Storage and About sections. A destructive row opens its confirmation, the
 * destructive button first. A failed clearing or sign-out shows the error notification with a retry.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenSourceCode: () -> Unit
) {
    val sizes = MaigoTheme.sizes
    val items = remember(state.server != null) { SettingsItem.of(state.server != null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val animated by rememberUpdatedState(LocalAnimationsEnabled.current)
    val currentItems by rememberUpdatedState(items)
    val currentOnAction by rememberUpdatedState(onAction)
    // The section asked by a tap (or a search result) stays lit until the user drags the list: at the top or the
    // bottom of the list its title may not reach the top, and the first visible item would name another section.
    var asked by remember { mutableStateOf<SettingsSection?>(null) }
    val visible by remember { derivedStateOf { visibleSection(listState, currentItems) } }
    val selected = asked ?: visible

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) asked = null }
    }
    LaunchedEffect(state.focusKey) {
        val id = state.focus ?: return@LaunchedEffect
        val key = state.focusKey
        try {
            val index = SettingsItem.holding(id)?.let(currentItems::indexOf) ?: -1
            if (index >= 0) {
                asked = SettingsIndex.sectionOf(id)
                listState.scrollTo(index, animated)
                delay(FOCUS_SHOWN_MS)
            }
        } finally {
            // Also when the page leaves the composition before the end: it must not scroll nor light again.
            currentOnAction(SettingsAction.FocusShown(key))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            MaigoTopBar(onBack = onBack, modifier = Modifier.padding(horizontal = sizes.screenHorizontalPadding))
            val jumpItems = SettingsSection.entries.map { section ->
                val description = stringResource(section.titleRes)
                MaigoJumpItem(section.icon, description, selected == section) {
                    asked = section
                    val index = currentItems.indexOf(SettingsItem.titleOf(section))
                    scope.launch { listState.scrollTo(index, animated) }
                }
            }.toImmutableList()
            MaigoJumpRow(
                items = jumpItems,
                searchDescription = stringResource(R.string.settings_search),
                onSearchClick = onOpenSearch,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = sizes.jumpRowBottom)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag(SettingsTags.LIST),
                contentPadding = PaddingValues(
                    start = sizes.screenHorizontalPadding,
                    end = sizes.screenHorizontalPadding,
                    bottom = sizes.screenBottomPadding
                )
            ) {
                items(items, key = { it.key }, contentType = { it.contentType }) { item ->
                    SettingsItemContent(item, state, onAction, onOpenLicenses, onOpenSourceCode)
                }
            }
        }
        MaigoNotificationHost(
            visible = state.error != null,
            text = when (state.error) {
                SettingsError.SignOut -> stringResource(R.string.settings_sign_out_failed)
                SettingsError.ClearCache, null -> stringResource(R.string.settings_clear_failed)
            },
            actionLabel = stringResource(R.string.settings_retry),
            onAction = { onAction(SettingsAction.RetryError) },
            onDismiss = { onAction(SettingsAction.DismissError) },
            modifier = Modifier
                .statusBarsPadding()
                .then(if (state.error != null) Modifier.testTag(SettingsTags.ERROR) else Modifier)
        )
        SettingsDialogs(state.dialog, onAction)
    }
}

/** The section of the first visible item, or the last section once the list cannot scroll further down. */
/** How long a focused row stays the page's focus: its highlight holds 1s, then fades out over 400ms. */
private const val FOCUS_SHOWN_MS = 1_500L

private fun visibleSection(listState: LazyListState, items: List<SettingsItem>): SettingsSection {
    if (!listState.canScrollForward && listState.canScrollBackward) return SettingsSection.entries.last()
    return items.getOrNull(listState.firstVisibleItemIndex)?.section ?: SettingsSection.Server
}

private suspend fun LazyListState.scrollTo(index: Int, animated: Boolean) {
    if (index < 0) return
    if (animated) animateScrollToItem(index) else scrollToItem(index)
}

@Composable
private fun SettingsItemContent(
    item: SettingsItem,
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenSourceCode: () -> Unit
) {
    when (item) {
        SettingsItem.ServerTitle -> SectionTitle(SettingsSection.Server, first = true)
        SettingsItem.Account -> state.server?.let { AccountHeader(it) }
        SettingsItem.Connection -> ConnectionGroup(state, onAction)
        SettingsItem.StorageTitle -> SectionTitle(SettingsSection.Storage, first = false)
        SettingsItem.Cache -> CacheGroup(state, onAction)
        SettingsItem.AboutTitle -> SectionTitle(SettingsSection.About, first = false)
        SettingsItem.AboutLogo -> AboutLogo()
        SettingsItem.Application -> ApplicationGroup(state, onOpenLicenses, onOpenSourceCode)
    }
}

@Composable
private fun SettingsDialogs(dialog: SettingsDialog?, onAction: (SettingsAction) -> Unit) {
    when (dialog) {
        SettingsDialog.SignOut -> MaigoDialog(
            title = stringResource(R.string.settings_sign_out_title),
            body = stringResource(R.string.settings_sign_out_body),
            confirmText = stringResource(R.string.settings_sign_out),
            onConfirm = { onAction(SettingsAction.ConfirmDialog) },
            dismissText = stringResource(R.string.settings_cancel),
            onDismiss = { onAction(SettingsAction.DismissDialog) },
            destructive = true
        )
        SettingsDialog.ClearCache -> MaigoDialog(
            title = stringResource(R.string.settings_clear_cache_title),
            body = stringResource(R.string.settings_clear_cache_body),
            confirmText = stringResource(R.string.settings_clear_cache),
            onConfirm = { onAction(SettingsAction.ConfirmDialog) },
            dismissText = stringResource(R.string.settings_cancel),
            onDismiss = { onAction(SettingsAction.DismissDialog) },
            destructive = true
        )
        null -> Unit
    }
}
