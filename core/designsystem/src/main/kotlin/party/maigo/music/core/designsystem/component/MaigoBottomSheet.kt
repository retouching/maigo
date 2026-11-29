package party.maigo.music.core.designsystem.component

import android.view.Gravity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val SHEET_SCRIM_TAG = "sheet-scrim"
internal const val SHEET_HANDLE_TAG = "sheet-handle"
internal const val SHEET_PANEL_TAG = "sheet-panel"

/**
 * Bottom sheet (validated mockups 5.x and 7.4, classes `.scrim`, `.sheet`, `.handle`): its own window over the
 * whole screen (so over the mini-player and the navigation bar), a `scrim` veil (72%) and a `surface` panel whose top
 * corners have a 28dp radius, with a 32 by 4dp `placeholder` handle 10dp under the top.
 * Only the entry slides (the dialog leaves at once on dismiss): the panel slides up when it
 * opens, and appears at once when the system « Remove animations » setting is on. Back and a tap on the veil (a
 * button announced « Close ») call [onDismiss]. Tall content scrolls inside 90% of the screen height.
 */
@Composable
fun MaigoBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            window?.setGravity(Gravity.BOTTOM)
        }
        SheetBody(onDismiss, modifier, content)
    }
}

@Composable
private fun SheetBody(onDismiss: () -> Unit, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val animations = LocalAnimationsEnabled.current
    var shown by remember { mutableStateOf(!animations) }
    LaunchedEffect(Unit) { shown = true }
    val closeLabel = stringResource(R.string.maigo_close)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The window's own height, measured: the configuration's screen height depends on the target SDK insets.
        val panelMaxHeight = maxHeight * sizes.sheetMaxHeightFraction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .testTag(SHEET_SCRIM_TAG)
                .semantics { contentDescription = closeLabel }
                .clickable(indication = null, interactionSource = null, role = Role.Button, onClick = onDismiss)
        )
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (animations) slideInVertically { it } else EnterTransition.None
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(max = panelMaxHeight)
                    .testTag(SHEET_PANEL_TAG)
                    .clip(MaigoTheme.shapes.sheet)
                    .background(colors.surface)
                    // Taps on the panel never reach the veil behind it.
                    .pointerInput(Unit) { detectTapGestures {} }
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(top = sizes.sheetTop, bottom = sizes.sheetBottom)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = sizes.sheetHandleGap)
                        .size(sizes.sheetHandleWidth, sizes.sheetHandleHeight)
                        .clip(MaigoTheme.shapes.handle)
                        .background(colors.placeholder)
                        .testTag(SHEET_HANDLE_TAG)
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    content = content
                )
            }
        }
    }
}
