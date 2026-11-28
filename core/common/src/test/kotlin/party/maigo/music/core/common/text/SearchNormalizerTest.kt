package party.maigo.music.core.common.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchNormalizerTest {
    @Test
    fun `lowercases and strips accents`() {
        assertEquals("beyonce", SearchNormalizer.normalize("Beyoncé"))
        assertEquals("eleve a l'ete", SearchNormalizer.normalize("Élevé À L'Été"))
    }

    @Test
    fun `folds full-width latin and digits to half-width`() {
        assertEquals("abc 123", SearchNormalizer.normalize("ＡＢＣ　１２３"))
    }

    @Test
    fun `folds half-width katakana to full-width and keeps japanese text`() {
        assertEquals("サイコ", SearchNormalizer.normalize("ｻｲｺ"))
        assertEquals("孤独サイコ", SearchNormalizer.normalize("孤独サイコ"))
        assertEquals("彗星ハネムーン", SearchNormalizer.normalize("彗星ハネムーン"))
    }

    @Test
    fun `keeps the dakuten of kana`() {
        assertEquals("ガ", SearchNormalizer.normalize("ガ"))
        assertEquals("ガ", SearchNormalizer.normalize("ｶﾞ"))
        assertEquals("ぱ", SearchNormalizer.normalize("ぱ"))
    }

    @Test
    fun `collapses and trims whitespace`() {
        assertEquals("mild gnu remix", SearchNormalizer.normalize("  Mild \t Gnu\n Remix  "))
    }

    @Test
    fun `is idempotent`() {
        val once = SearchNormalizer.normalize("Ｂｅｙｏｎｃé ｶﾞ")
        assertEquals(once, SearchNormalizer.normalize(once))
    }

    @Test
    fun `blank input gives an empty string`() {
        assertEquals("", SearchNormalizer.normalize(" 　 "))
    }
}
