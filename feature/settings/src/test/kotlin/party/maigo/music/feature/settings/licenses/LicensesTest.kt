package party.maigo.music.feature.settings.licenses

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import party.maigo.music.feature.settings.R

/** A report and texts in memory; ids and names are the real formats, the versions invented. */
class FakeLicenseSource(private val report: String = REPORT, private val assets: Map<String, String> = emptyMap()) :
    LicenseSource {
    override suspend fun libraries(): List<LibraryLicense> = parseLicenseReport(report)

    override suspend fun ownText(library: LibraryLicense): String? =
        assets["licenses/artifacts/${library.groupId}/${library.artifactId}.txt"]

    override suspend fun spdxText(identifier: String): String? = assets["licenses/spdx/$identifier.txt"]

    override suspend fun asset(path: String): String? = assets[path]

    companion object {
        val REPORT = """
            [
              {"groupId":"net.zetetic","artifactId":"sqlcipher-android","version":"9.9.9","name":"sqlcipher-android",
               "unknownLicenses":[{"name":null,"url":"https://www.zetetic.net/sqlcipher/license/"}],
               "scm":{"url":"https://example.org"}},
              {"groupId":"androidx.activity","artifactId":"activity","version":"9.9.9","name":"Activity",
               "spdxLicenses":[{"identifier":"Apache-2.0","name":"Apache License 2.0",
               "url":"https://www.apache.org/licenses/LICENSE-2.0"}]},
              {"groupId":"org.example","artifactId":"nameless","version":"1.0",
               "spdxLicenses":[{"identifier":"MIT","name":"MIT License","url":"https://opensource.org/licenses/MIT"}]}
            ]
        """.trimIndent()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LicensesTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the report gives the libraries sorted by name, a nameless one under its artifact id`() {
        val libraries = parseLicenseReport(FakeLicenseSource.REPORT)
        assertEquals(listOf("Activity", "nameless", "sqlcipher-android"), libraries.map { it.name })
        assertEquals("lib:androidx.activity:activity", libraries[0].id)
        assertEquals("androidx.activity:activity:9.9.9", libraries[0].coordinates)
        assertEquals("Apache-2.0", libraries[0].licenses.single().identifier)
        val sqlcipher = libraries[2].licenses.single()
        assertNull(sqlcipher.identifier)
        assertEquals("https://www.zetetic.net/sqlcipher/license/", sqlcipher.name)
    }

    @Test
    fun `library ids round trip and other ids are no library`() {
        assertEquals(
            "androidx.activity" to "activity",
            LicenseIds.libraryOf(LicenseIds.library("androidx.activity", "activity"))
        )
        assertNull(LicenseIds.libraryOf(LicenseIds.GONIC))
    }

    @Test
    fun `the list shows each library with its license names`() = runTest(main) {
        val viewModel = LicensesViewModel(FakeLicenseSource())
        assertNull(viewModel.uiState.value.libraries)
        runCurrent()
        val rows = viewModel.uiState.value.libraries.orEmpty()
        assertEquals("Activity", rows[0].name)
        assertEquals("Apache License 2.0", rows[0].licenses)
    }

    private fun text(id: String, source: LicenseSource): LicenseTextUiState {
        val viewModel = LicenseTextViewModel(SavedStateHandle(mapOf("id" to id)), source)
        scheduler.runCurrent()
        return viewModel.uiState.value
    }

    @Test
    fun `a library shows its own notice first, else its SPDX text, else the license name and address`() =
        runTest(main) {
            val source = FakeLicenseSource(
                assets = mapOf(
                    "licenses/artifacts/net.zetetic/sqlcipher-android.txt" to "ZETETIC notice",
                    "licenses/spdx/Apache-2.0.txt" to "Apache text"
                )
            )
            val sqlcipher = text(LicenseIds.library("net.zetetic", "sqlcipher-android"), source)
            assertFalse(sqlcipher.loading)
            assertEquals(UiText.Plain("sqlcipher-android"), sqlcipher.title)
            assertEquals(UiText.Plain("net.zetetic:sqlcipher-android:9.9.9"), sqlcipher.subtitle)
            assertEquals(listOf(UiText.Plain("ZETETIC notice")), sqlcipher.body)
            assertEquals(
                listOf(UiText.Plain("Apache text")),
                text(LicenseIds.library("androidx.activity", "activity"), source).body
            )
            assertEquals(
                listOf(UiText.Plain("MIT License\nhttps://opensource.org/licenses/MIT")),
                text(LicenseIds.library("org.example", "nameless"), source).body
            )
        }

    @Test
    fun `fonts and icons show their bundled license, logos their notice with the Gonic credit`() = runTest(main) {
        val source = FakeLicenseSource(assets = mapOf("licenses/OFL-Sora.txt" to "OFL text"))
        val sora = text(LicenseIds.SORA, source)
        assertEquals(UiText.Res(R.string.settings_name_sora), sora.title)
        assertEquals(UiText.Res(R.string.settings_license_ofl), sora.subtitle)
        assertEquals(listOf(UiText.Plain("OFL text")), sora.body)
        val gonic = text(LicenseIds.GONIC, source)
        assertEquals(UiText.Res(R.string.settings_logo_gonic_credit), gonic.subtitle)
        assertEquals(listOf(UiText.Res(R.string.settings_logo_gonic_text)), gonic.body)
    }

    @Test
    fun `an unknown id shows nothing`() = runTest(main) {
        val state = text("lib:org.example:missing", FakeLicenseSource())
        assertFalse(state.loading)
        assertNull(state.title)
    }
}
