package party.maigo.music

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CopyRulesTest {
    private val entry = Regex("""<(string|plurals|string-array)\s+([^>]*)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val nameAttribute = Regex("""name="([^"]+)"""")
    private val forbiddenSymbols = listOf("·", "•", "—")
    private val frenchSecondPerson = wordsRegex("tu", "vous", "ton", "ta", "tes", "votre", "vos")
    private val englishSecondPerson = wordsRegex("you", "your")
    private val capitalizedName = Regex("""\bMaigo\b""")

    private class Entry(val name: String, val text: String)

    private fun wordsRegex(vararg words: String) =
        Regex("""(?<![\p{L}\p{N}_])(${words.joinToString("|")})(?![\p{L}\p{N}_])""", RegexOption.IGNORE_CASE)

    private fun root(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    private fun resourceDirectories(): List<File> = root().walkTopDown()
        .onEnter { it.name != "build" && !it.name.startsWith(".") }
        .filter { it.isDirectory && it.name == "res" && it.parentFile?.name == "main" }
        .toList()

    private fun entries(file: File): List<Entry> = entry.findAll(file.readText()).mapNotNull { match ->
        val attributes = match.groupValues[2]
        if ("translatable=\"false\"" in attributes) return@mapNotNull null
        val name = nameAttribute.find(attributes)?.groupValues?.get(1) ?: return@mapNotNull null
        Entry(name, match.groupValues[3].replace(Regex("""<[^>]+>"""), " "))
    }.toList()

    private fun stringFiles(language: String? = null): List<File> = resourceDirectories().flatMap { res ->
        res.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") }
            .filter { language == null || it.name == language }
            .map { File(it, "strings.xml") }
            .filter { it.isFile }
    }

    @Test
    fun `the repository holds string resources to check`() {
        assertTrue(stringFiles("values").isNotEmpty())
        assertTrue(stringFiles("values-fr").isNotEmpty())
    }

    @Test
    fun `every module declares the same keys in English and French`() {
        val mismatches = resourceDirectories().mapNotNull { res ->
            val english = File(res, "values/strings.xml").takeIf { it.isFile }?.let(::entries).orEmpty()
            val french = File(res, "values-fr/strings.xml").takeIf { it.isFile }?.let(::entries).orEmpty()
            val en = english.map { it.name }.toSet()
            val fr = french.map { it.name }.toSet()
            if (en == fr) null else "${res.parentFile?.parentFile?.name}: ${(en - fr) + (fr - en)}"
        }
        assertEquals(emptyList<String>(), mismatches)
    }

    @Test
    fun `no string uses a separator symbol`() {
        val offenders = stringFiles().flatMap { file ->
            entries(file).filter { e -> forbiddenSymbols.any { it in e.text } }.map { "${file.path}:${it.name}" }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `French strings never address the reader`() {
        val offenders = stringFiles("values-fr").flatMap { file ->
            entries(file).filter { frenchSecondPerson.containsMatchIn(it.text) }.map { "${file.path}:${it.name}" }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `English strings never address the reader`() {
        val offenders = stringFiles("values").flatMap { file ->
            entries(file).filter { englishSecondPerson.containsMatchIn(it.text) }.map { "${file.path}:${it.name}" }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `maigo is never capitalized`() {
        val offenders = stringFiles().flatMap { file ->
            entries(file).filter { capitalizedName.containsMatchIn(it.text) }.map { "${file.path}:${it.name}" }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the copy rules flag planted violations`() {
        assertTrue(frenchSecondPerson.containsMatchIn("Votre serveur"))
        assertTrue(frenchSecondPerson.containsMatchIn("Où est tu ?"))
        assertTrue(!frenchSecondPerson.containsMatchIn("Tuile et vosges"))
        assertTrue(englishSecondPerson.containsMatchIn("Is it Your server"))
        assertTrue(!englishSecondPerson.containsMatchIn("YouTube"))
        assertTrue(capitalizedName.containsMatchIn("Maigo"))
    }
}
