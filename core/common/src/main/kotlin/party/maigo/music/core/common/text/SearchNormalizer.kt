package party.maigo.music.core.common.text

import java.text.Normalizer
import java.util.Locale

/**
 * Turns a text into its search form: NFKC (full-width to half-width, half-width kana to full-width),
 * lowercase, accents removed, whitespace folded. Applied to indexed texts (`*_norm` columns) and to queries.
 * Kana voicing marks are kept: accents are removed only from Latin combining marks (U+0300 to U+036F).
 */
object SearchNormalizer {
    /**
     * Bump on every change of [normalize]: the search index stores it and, when it differs, refills every
     * `*_norm` column and rebuilds the index.
     */
    const val VERSION = 1

    private val combiningMarks = Regex("[\\u0300-\\u036F]")
    private val whitespace = Regex("\\s+")

    fun normalize(text: String): String {
        val compat = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val unaccented = Normalizer.normalize(compat, Normalizer.Form.NFD).replace(combiningMarks, "")
        return Normalizer.normalize(unaccented, Normalizer.Form.NFC).replace(whitespace, " ").trim()
    }
}
