package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val SHADOW_ALPHA = 0.28f

/** One tab of [MaigoBottomBar]. Without [onClick] the tab is inert: announced as selected, no click action. */
@Immutable
class MaigoBottomBarItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: (() -> Unit)? = null
)

/**
 * Bottom navigation bar: `background` with a 1dp `divider` top border and a light shadow cast upward (the only
 * shadow of the app). Icon 22dp over an 11sp label; the active tab is `text`, the others `textSecondary`. A single
 * tab sits 36dp from the start, several (four in the app) each take an equal share of the width. The bar extends
 * under the system navigation bar.
 * The shadow is drawn above the bar's bounds: a parent that clips to its bounds (`clipToBounds`, `clip`) hides it,
 * so the host must not clip the area over the bar.
 */
@Composable
fun MaigoBottomBar(items: ImmutableList<MaigoBottomBarItem>, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val single = items.size == 1
    val shadowColors = remember(colors.scrim) { listOf(Color.Transparent, colors.scrim.copy(alpha = SHADOW_ALPHA)) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                val shadowHeight = sizes.bottomBarShadow.toPx()
                val brush = Brush.verticalGradient(
                    colors = shadowColors,
                    startY = -shadowHeight,
                    endY = 0f
                )
                onDrawBehind {
                    drawRect(brush, topLeft = Offset(0f, -shadowHeight), size = Size(size.width, shadowHeight))
                }
            }
            .background(colors.background)
            .drawBehind {
                drawRect(colors.divider, size = Size(size.width, sizes.divider.toPx()))
            }
            .navigationBarsPadding()
            .padding(
                start = if (single) sizes.bottomBarSingleTabInset else MaigoTheme.spacing.s4,
                top = sizes.bottomBarTopPadding,
                end = MaigoTheme.spacing.s4,
                bottom = sizes.bottomBarBottomPadding
            )
            .selectableGroup(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item -> BottomBarTab(item, if (single) Modifier else Modifier.weight(1f)) }
    }
}

@Composable
private fun BottomBarTab(item: MaigoBottomBarItem, modifier: Modifier = Modifier) {
    val color = if (item.selected) MaigoTheme.colors.text else MaigoTheme.colors.textSecondary
    val shape = MaigoTheme.shapes.line
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .maigoFocusRing(interactionSource, shape)
            .then(
                if (item.onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {
                        selected = item.selected
                        role = Role.Tab
                    }
                } else {
                    Modifier.selectable(
                        selected = item.selected,
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Tab,
                        onClick = item.onClick
                    )
                }
            )
            .padding(horizontal = MaigoTheme.spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.bottomBarLabelGap)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.bottomBarIcon),
            tint = color
        )
        Text(
            text = item.label,
            style = MaigoTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
