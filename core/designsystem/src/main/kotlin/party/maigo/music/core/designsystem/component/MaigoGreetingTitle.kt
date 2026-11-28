package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import party.maigo.music.core.designsystem.theme.MaigoTheme

private val GreetingMinFontSize = 20.sp

/**
 * Home title « [greeting] [name] »: Sora 700, [name] in `primary`. On one line, the size steps down from 26sp to
 * 20sp until the text fits, then the end is cut with « … ». Announced as a heading.
 */
@Composable
fun MaigoGreetingTitle(greeting: String, name: String, modifier: Modifier = Modifier) {
    val colors = MaigoTheme.colors
    val base = MaigoTheme.typography.displaySmall
    val text = remember(greeting, name, colors.primary) {
        buildAnnotatedString {
            append(greeting)
            append(' ')
            withStyle(SpanStyle(color = colors.primary)) { append(name) }
        }
    }
    val style = remember(base, colors.text) { base.copy(color = colors.text, lineHeight = TextUnit.Unspecified) }
    BasicText(
        text = text,
        modifier = modifier.semantics { heading() },
        style = style,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = GreetingMinFontSize, maxFontSize = base.fontSize)
    )
}
