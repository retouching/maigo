package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import party.maigo.music.core.designsystem.theme.MaigoTheme

private enum class DividedSlot { Items, Dividers }

/** Stacks its children vertically with a 1dp `divider` line between consecutive children. */
@Composable
internal fun MaigoDividedColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dividerColor = MaigoTheme.colors.divider
    val thickness = MaigoTheme.sizes.divider
    SubcomposeLayout(modifier = modifier) { constraints ->
        val lineHeight = thickness.roundToPx()
        val childConstraints = Constraints(
            minWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth,
            maxWidth = constraints.maxWidth
        )
        val items = subcompose(DividedSlot.Items, content).map { it.measure(childConstraints) }
        val width = items.maxOfOrNull { it.width } ?: constraints.minWidth
        val dividers = subcompose(DividedSlot.Dividers) {
            repeat((items.size - 1).coerceAtLeast(0)) { Box(Modifier.background(dividerColor)) }
        }.map { it.measure(Constraints.fixed(width, lineHeight)) }
        val height = items.sumOf { it.height } + dividers.size * lineHeight
        layout(width, height) {
            var y = 0
            items.forEachIndexed { index, item ->
                item.placeRelative(0, y)
                y += item.height
                dividers.getOrNull(index)?.let {
                    it.placeRelative(0, y)
                    y += lineHeight
                }
            }
        }
    }
}
