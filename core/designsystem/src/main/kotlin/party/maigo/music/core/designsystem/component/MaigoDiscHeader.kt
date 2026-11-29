package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Disc separator of a multi-disc album (mockup 2.3): disc icon and « Disc N », 13sp 500 `textSecondary`, 24dp
 * above and 4dp below.
 */
@Composable
fun MaigoDiscHeader(number: Int, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val typography = MaigoTheme.typography
    val style = remember(typography) { typography.bodyMedium.copy(fontWeight = FontWeight.Medium) }
    Row(
        modifier = modifier
            .padding(top = sizes.discTop, bottom = sizes.discBottom)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(sizes.discGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = MaigoIcons.Disc,
            contentDescription = null,
            modifier = Modifier.size(sizes.discIcon),
            tint = MaigoTheme.colors.textSecondary
        )
        Text(
            text = stringResource(R.string.maigo_disc, number),
            style = style,
            color = MaigoTheme.colors.textSecondary
        )
    }
}
