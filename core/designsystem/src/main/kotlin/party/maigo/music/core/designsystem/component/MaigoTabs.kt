package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Pill track in `surface` with the selected tab in `surfaceHigh`. Each tab keeps a 48dp touch area while the
 * visible track hugs the tabs.
 */
@Composable
fun MaigoTabs(tabs: ImmutableList<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaigoTheme.colors
    val sizes = MaigoTheme.sizes
    var tabHeight by remember { mutableIntStateOf(0) }
    Row(
        modifier = modifier
            .selectableGroup()
            .drawBehind {
                val trackHeight = if (tabHeight == 0) size.height else tabHeight + 2 * sizes.trackPadding.toPx()
                drawRoundRect(
                    color = colors.surface,
                    topLeft = Offset(0f, (size.height - trackHeight) / 2),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2)
                )
            }
            .padding(horizontal = sizes.trackPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interactionSource = remember { MutableInteractionSource() }
            Text(
                text = label,
                style = MaigoTheme.typography.labelLarge,
                color = if (selected) colors.text else colors.textSecondary,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .onSizeChanged { tabHeight = it.height }
                    .clip(MaigoTheme.shapes.pill)
                    .background(if (selected) colors.surfaceHigh else Color.Transparent)
                    .maigoFocusRing(interactionSource, MaigoTheme.shapes.pill)
                    .selectable(
                        selected = selected,
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Tab,
                        onClick = { onSelect(index) }
                    )
                    .padding(horizontal = sizes.tabHorizontalPadding, vertical = sizes.tabVerticalPadding)
            )
        }
    }
}
