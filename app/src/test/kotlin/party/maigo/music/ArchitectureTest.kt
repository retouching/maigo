package party.maigo.music

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

    @Test
    fun `the favorites feature module is declared`() {
        assertTrue(File(projectRoot(), "feature/favorites/build.gradle.kts").isFile)
        assertTrue(File(projectRoot(), "settings.gradle.kts").readText().contains("include(\":feature:favorites\")"))
    }

    @Test
    fun `CoroutineScope is only built by AppModule and PassphraseOpenHelperFactory`() {
        Konsist.scopeFromProduction()
            .files
            .filterNot { it.name == "AppModule" || it.name == "PassphraseOpenHelperFactory" }
            .assertFalse { file -> coroutineScopeConstruction.containsMatchIn(file.text) }
    }

    @Test
    fun `the CoroutineScope rule flags planted violations`() {
        assertTrue(coroutineScopeConstruction.containsMatchIn("val s = CoroutineScope(Job())"))
        assertTrue(coroutineScopeConstruction.containsMatchIn("val s = CoroutineScope (Job())"))
        assertFalse(coroutineScopeConstruction.containsMatchIn("val s: CoroutineScope = injected"))
        assertFalse(coroutineScopeConstruction.containsMatchIn("import kotlinx.coroutines.CoroutineScope"))
    }

    private fun projectRoot(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    @Test
    fun `room entities never hold a server address or credentials`() {
        val forbidden = setOf("baseUrl", "username", "password", "path", "comment", "artistImageUrl")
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

    @Test
    fun `production code sets the user agent only through UserAgent`() {
        val files = Konsist.scopeFromProduction().files
        assertTrue(files.any { it.path.slashed().endsWith("/$USER_AGENT_PATH") })
        assertEquals(
            emptyList<String>(),
            files.filter { userAgentViolation(it.path, it.text) }.map { it.path }
        )
    }

    @Test
    fun `production code builds OkHttp clients and opens connections only in core network`() {
        val files = Konsist.scopeFromProduction().files
        assertEquals(
            emptyList<String>(),
            files.filter { httpStackViolation(it.path, it.text) }.map { it.path }
        )
    }

    @Test
    fun `the rule scope holds the known production files`() {
        val files = Konsist.scopeFromProduction().files
        fun inScope(suffix: String) = files.filter { it.path.slashed().endsWith("/$suffix") }
        val module = inScope(NETWORK_ROOT + "di/NetworkModule.kt").single()
        assertFalse(httpStackViolation(module.path, module.text), "NetworkModule is allowed to build the client")
        assertTrue(module.text.contains("OkHttpClient.Builder"))
        val app = inScope("app/src/main/kotlin/party/maigo/music/MainActivity.kt").single()
        assertFalse(userAgentViolation(app.path, app.text))
        assertFalse(httpStackViolation(app.path, app.text))
        assertTrue(inScope(USER_AGENT_INTERCEPTOR_PATH).single().text.contains("User-Agent"))
    }

    @Test
    fun `the user agent rule flags planted violations`() {
        val other = "/repo/feature/x/src/main/kotlin/UserAgent.kt"
        listOf(
            """val h = "User-Agent"""",
            """val h = "user-agent"""",
            """val h = "USER-AGENT"""",
            """val h = "User-" + "Agent"""",
            """val h = HttpHeaders.UserAgent""",
            """const val USER_AGENT = "x"""",
            """System.getProperty("http.agent")""",
            """val ua = "maigo/1.0""""
        ).forEach { assertTrue(userAgentViolation(other, it), "missed: $it") }
        assertFalse(userAgentViolation(other, """val s = "server/maigo""""))
        assertFalse(userAgentViolation(other, "val ua: UserAgent = injected"))
    }

    @Test
    fun `the user agent allowlist is by full path`() {
        assertFalse(userAgentViolation("/repo/$USER_AGENT_PATH", """val ua = "maigo/1.0""""))
        assertFalse(userAgentViolation("/repo/$USER_AGENT_INTERCEPTOR_PATH", """val h = "User-Agent""""))
        assertTrue(userAgentViolation("/repo/feature/x/src/main/kotlin/UserAgent.kt", """val ua = "maigo/1.0""""))
    }

    @Test
    fun `the http stack rule flags planted violations`() {
        val data = "/repo/core/data/src/main/kotlin/A.kt"
        listOf(
            "val c = OkHttpClient.Builder().build()",
            "val c = OkHttpClient()",
            "val c = OkHttpClient ()",
            "val c = OkHttpClient\n    .Builder()",
            "val c = OkHttpClient\n    ()",
            "import okhttp3.OkHttpClient.Builder",
            "typealias B = OkHttpClient.Builder",
            "val f = DefaultHttpDataSource.Factory()",
            "val c = url.openConnection()",
            "val c = url.openConnection ()",
            "val c: HttpURLConnection",
            "val c = CronetDataSource.Factory()",
            "import java.net.http.HttpClient",
            "webView.loadUrl(address)",
            "loadUrl(address)",
            "val f = DefaultDataSource.Factory(context)",
            "val m = DefaultMediaSourceFactory(context)",
            "val m = DefaultMediaSourceFactory(applicationContext)"
        ).forEach { assertTrue(httpStackViolation(data, it), "missed: $it") }
        assertFalse(httpStackViolation(data, "val c: OkHttpClient = injected"))
        assertFalse(httpStackViolation(data, "fun provideOkHttpClient(x: Int) = x"))
        assertFalse(httpStackViolation(data, "val b = client.newBuilder()"))
        assertFalse(httpStackViolation(data, "val m = DefaultMediaSourceFactory(context, okHttpFactory)"))
        assertFalse(httpStackViolation(NETWORK_FILE, "val c = OkHttpClient.Builder().build()"))
        assertFalse(httpStackViolation(NETWORK_FILE, "val c = url.openConnection()"))
    }
}

private const val NETWORK_ROOT = "core/network/src/main/kotlin/party/maigo/music/core/network/"
private const val USER_AGENT_PATH = NETWORK_ROOT + "UserAgent.kt"
private const val USER_AGENT_INTERCEPTOR_PATH = NETWORK_ROOT + "UserAgentInterceptor.kt"
private const val NETWORK_FILE = "/repo/" + NETWORK_ROOT + "Other.kt"

private val userAgentAllowedPaths = setOf(USER_AGENT_PATH, USER_AGENT_INTERCEPTOR_PATH)

private val userAgentPatterns = listOf(
    Regex("""(?i)"\s*user[-_ ]?agent"""),
    Regex("""(?i)"user-"\s*\+"""),
    Regex("""\bUSER_AGENT\b"""),
    Regex("""HttpHeaders\s*\.\s*UserAgent"""),
    Regex("""(?i)"http\.agent""""),
    Regex(""""maigo/""")
)

private val httpStackPatterns = listOf(
    Regex("""\bOkHttpClient\s*(\.\s*Builder\b|\()"""),
    Regex("""okhttp3\.OkHttpClient\.Builder"""),
    Regex("""DefaultHttpDataSource|\bDefaultDataSource\b|CronetDataSource|HttpURLConnection|java\.net\.http"""),
    Regex("""DefaultMediaSourceFactory\s*\(\s*[\w.]*[cC]ontext\w*\s*\)"""),
    Regex("""\bopenConnection\s*\("""),
    Regex("""\bloadUrl\s*\(""")
)

private val coroutineScopeConstruction = Regex("""\bCoroutineScope\s*\(""")

private fun String.slashed() = replace('\\', '/')

private fun userAgentViolation(path: String, text: String): Boolean =
    userAgentAllowedPaths.none { path.slashed().endsWith("/$it") } && userAgentPatterns.any { it.containsMatchIn(text) }

private fun httpStackViolation(path: String, text: String): Boolean =
    !path.slashed().contains("/core/network/src/main/") && httpStackPatterns.any { it.containsMatchIn(text) }
