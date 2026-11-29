package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val SORT_CHECK_TAG = "sort-check"

/** Opens under the anchor with the right edges aligned (the end of the screen), kept inside the window. */
private object BelowAnchorEnd : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(
            0,
            (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        )
        val below = anchorBounds.bottom
        val y = if (below + popupContentSize.height <= windowSize.height) {
            below
        } else {
            (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}

/**
 * Floating « Sort by » menu (validated mockup 6.4, class `.pop`): `surfaceHigh`, 16dp radius, 180dp wide, the
 * header « Sort by » (11sp `label`) then one 44dp option per [options] entry (14sp) with a `primary` check on
 * [selectedIndex]. Declare it inside the box of the sort button: it opens under that button, end-aligned. A choice
 * calls [onSelect] then [onDismiss]; Back and a tap outside call [onDismiss]. Options are one radio group.
 */
@Composable
fun MaigoSortMenu(options: ImmutableList<String>, selectedIndex: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    Popup(
        popupPositionProvider = BelowAnchorEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Column(
            modifier = Modifier
                .width(sizes.popupWidth)
                .clip(MaigoTheme.shapes.alert)
                .background(colors.surfaceHigh)
                .padding(vertical = sizes.popupVerticalPadding)
                .selectableGroup()
        ) {
            Text(
                text = stringResource(R.string.maigo_sort_by),
                style = MaigoTheme.typography.labelSmall,
                color = colors.label,
                modifier = Modifier
                    .semantics { heading() }
                    .padding(
                        start = sizes.popupHorizontalPadding,
                        end = sizes.popupHorizontalPadding,
                        top = sizes.popupHeaderTop,
                        bottom = sizes.popupHeaderBottom
                    )
            )
            options.forEachIndexed { index, label ->
                SortOption(
                    label = label,
                    selected = index == selectedIndex,
                    onClick = {
                        onSelect(index)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun SortOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.popupOptionHeight)
            .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = sizes.popupHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaigoTheme.typography.bodyLarge,
            color = MaigoTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = MaigoIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(sizes.popupCheck).testTag(SORT_CHECK_TAG),
                tint = MaigoTheme.colors.primary
            )
        }
    }
}
