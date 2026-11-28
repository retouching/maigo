package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Read-only info card: key in `textSecondary` on the left, value in `text` on the right, 1dp dividers. */
@Composable
fun MaigoKeyValueCard(items: ImmutableList<MaigoKeyValue>, modifier: Modifier = Modifier) {
    MaigoDividedColumn(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaigoTheme.shapes.card)
            .background(MaigoTheme.colors.surface)
    ) {
        items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .padding(
                        horizontal = MaigoTheme.sizes.rowHorizontalPadding,
                        vertical = MaigoTheme.sizes.rowVerticalPadding
                    ),
                horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s12),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = item.key, style = MaigoTheme.typography.bodyLarge, color = MaigoTheme.colors.textSecondary)
                Text(
                    text = item.value,
                    style = MaigoTheme.typography.bodyLarge,
                    color = MaigoTheme.colors.text,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
