package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Section title (Sora 17sp 700), 22dp above and 10dp below. Announced as a heading. */
@Composable
fun MaigoSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaigoTheme.typography.titleMedium,
        color = MaigoTheme.colors.text,
        modifier = modifier
            .padding(top = MaigoTheme.sizes.sectionTop, bottom = MaigoTheme.sizes.sectionBottom)
            .semantics { heading() }
    )
}
