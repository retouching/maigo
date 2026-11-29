package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import java.text.Normalizer
import java.util.Locale
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * Text whose parts matching [query] are painted `primary` (results of the settings search). Every word of the query
 * is looked for, ignoring case and accents. The [AnnotatedString] and the colored style are built in `remember`s
 * keyed on their inputs, so scrolling and recomposition allocate nothing. An empty query shows [text] as is.
 */
@Composable
fun MaigoHighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1
) {
    val primary = MaigoTheme.colors.primary
    val annotated = remember(text, query, primary) {
        buildAnnotatedString {
            append(text)
            highlightRanges(text, query).forEach {
                addStyle(SpanStyle(color = primary), it.first, it.last + 1)
            }
        }
    }
    val colored = remember(style, color) { style.copy(color = color) }
    BasicText(
        text = annotated,
        style = colored,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

private val combiningMarks = Regex("\\p{Mn}+")
private val whitespace = Regex("[\\s\\p{Z}]+")

/** Case-folded, accent-free form of one code point (compatibility forms such as ﬁ become fi). */
private fun foldPiece(piece: String): String =
    Normalizer.normalize(piece.lowercase(Locale.ROOT).replace('ς', 'σ'), Normalizer.Form.NFKD)
        .replace(combiningMarks, "")

private fun fold(text: String): String = text.codePoints().toArray()
    .joinToString("") { foldPiece(String(Character.toChars(it))) }

private class Folded(val text: String, val starts: IntArray, val ends: IntArray)

/** Folded [text] plus, per folded char, the first and last index of the source code point it came from. */
private fun foldWithSources(text: String): Folded {
    val folded = StringBuilder(text.length)
    val starts = ArrayList<Int>(text.length)
    val ends = ArrayList<Int>(text.length)
    var index = 0
    while (index < text.length) {
        val count = Character.charCount(text.codePointAt(index))
        val base = foldPiece(text.substring(index, index + count))
        folded.append(base)
        repeat(base.length) {
            starts += index
            ends += index + count - 1
        }
        index += count
    }
    return Folded(folded.toString(), starts.toIntArray(), ends.toIntArray())
}

/** Last index of the range ending at [end], extended over the combining marks that follow it. */
private fun extendOverMarks(text: String, end: Int): Int {
    var last = end
    while (last + 1 < text.length && Character.getType(text[last + 1]) == Character.NON_SPACING_MARK.toInt()) last++
    return last
}

/**
 * Inclusive ranges of [text] matching a word of [query], accents and case ignored, merged when they touch. A
 * decomposed accent stays inside its range. Every range lies within [text]; a query without letters (a lone
 * combining mark) matches nothing.
 */
internal fun highlightRanges(text: String, query: String): List<IntRange> {
    val words = fold(query).split(whitespace).filter { it.isNotEmpty() }
    if (words.isEmpty() || text.isEmpty()) return emptyList()
    val source = foldWithSources(text)
    val found = ArrayList<IntRange>()
    words.forEach { word ->
        var from = source.text.indexOf(word)
        while (from >= 0) {
            val last = extendOverMarks(text, source.ends[from + word.length - 1])
            found += source.starts[from]..last
            from = source.text.indexOf(word, from + word.length)
        }
    }
    val merged = ArrayList<IntRange>(found.size)
    found.sortedBy { it.first }.forEach { range ->
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}
