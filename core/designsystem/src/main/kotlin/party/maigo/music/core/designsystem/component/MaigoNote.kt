package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Secondary note: centered, `textSecondary`, pushed to the bottom just above the primary button. */
@Composable
fun MaigoNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaigoTheme.typography.bodySmall,
        color = MaigoTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth()
    )
}
