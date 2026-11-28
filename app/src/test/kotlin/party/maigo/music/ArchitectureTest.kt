package party.maigo.music

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val qualifiedReference = Regex("""party\.maigo\.music\.(core|feature)\.[\w.]+""")

class ArchitectureTest {
    @Test
    fun `production code never imports Firebase or Google Play Services`() {
        Konsist.scopeFromProduction()
            .files
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("com.google.firebase.") ||
                        imp.name.startsWith("com.google.android.gms.")
                }
            }
    }

    @Test
    fun `android util Log is never imported outside core security`() {
        Konsist.scopeFromProduction()
            .files
            .filterNot { it.moduleName == "core/security" }
            .assertFalse { file ->
                file.hasImport { it.name == "android.util.Log" }
            }
    }

    @Test
    fun `core model never imports android or androidx io packages`() {
        Konsist.scopeFromModule("core/model")
            .files
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("android.") ||
                        imp.name.startsWith("okhttp3.") ||
                        imp.name.startsWith("androidx.room.")
                }
            }
    }

    @Test
    fun `feature modules never import network, database or another feature`() {
        val features = Konsist.scopeFromProduction().files.filter { it.moduleName.startsWith("feature/") }
        assertTrue(features.isNotEmpty())
        features.assertFalse { file ->
            val own = file.moduleName.removePrefix("feature/")
            val references = file.imports.map { it.name } + qualifiedReference.findAll(file.text).map { it.value }
            val ownPackage = "party.maigo.music.feature.$own"
            references.any { name ->
                val ownFeature = name == ownPackage || name.startsWith("$ownPackage.")
                name.startsWith("party.maigo.music.core.network") ||
                    name.startsWith("party.maigo.music.core.database") ||
                    (name.startsWith("party.maigo.music.feature.") && !ownFeature)
            }
        }
    }

    @Test
    fun `feature build files never depend on network, database or another feature`() {
        val buildFiles = File(projectRoot(), "feature").listFiles().orEmpty()
            .map { File(it, "build.gradle.kts") }
            .filter { it.isFile }
        assertTrue(buildFiles.isNotEmpty())
        val forbidden = Regex("""projects\.(core\.network|core\.database|feature\.\w+)""")
        val offenders = buildFiles.filter {
            forbidden.containsMatchIn(it.readText())
        }.map { it.parentFile?.name.orEmpty() }
        assertEquals(emptyList<String>(), offenders)
    }

    private fun projectRoot(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    @Test
    fun `room entities never hold a server address or credentials`() {
        val forbidden = setOf("baseUrl", "username", "password")
        val entities = Konsist.scopeFromModule("core/database").classes().filter { it.hasAnnotationWithName("Entity") }
        assertTrue(entities.isNotEmpty())
        entities.assertFalse { entity ->
            entity.properties().any { it.name in forbidden } ||
                entity.primaryConstructor?.parameters.orEmpty().any { it.name in forbidden }
        }
    }

    @Test
    fun `Dispatchers is only referenced by DefaultDispatcherProvider`() {
        Konsist.scopeFromProduction()
            .files
            .filterNot { it.moduleName == "core/testing" || it.name == "DefaultDispatcherProvider" }
            .assertFalse { file ->
                file.hasImport { it.name == "kotlinx.coroutines.Dispatchers" } ||
                    file.text.contains("Dispatchers.")
            }
    }

    @Test
    fun `System currentTimeMillis is only called by SystemClock`() {
        Konsist.scopeFromProduction()
            .files
            .filterNot { it.name == "SystemClock" }
            .assertFalse { file -> file.text.contains("currentTimeMillis") }
    }

    @Test
    fun `feature server never uses SavedStateHandle`() {
        val files = Konsist.scopeFromProduction().files.filter { it.moduleName == "feature/server" }
        assertTrue(files.isNotEmpty())
        files.assertFalse { file ->
            file.hasImport { it.name == "androidx.lifecycle.SavedStateHandle" } ||
                file.text.contains("androidx.lifecycle.SavedStateHandle") ||
                file.classes().any { cls ->
                    cls.primaryConstructor?.parameters.orEmpty().any { it.type.name.startsWith("SavedStateHandle") }
                }
        }
    }
}
