package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Footer under a list (« 12 titres, 52 min »): 12sp `textSecondary`, centered, 16dp above and below. */
@Composable
fun MaigoListFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaigoTheme.typography.bodySmall,
        color = MaigoTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(vertical = MaigoTheme.sizes.footerVerticalPadding)
    )
}
