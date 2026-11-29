package party.maigo.music.feature.settings.licenses

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

/** The catalog against the assets this module ships (the build report itself lives in the app's assets). */
@RunWith(RobolectricTestRunner::class)
class LicenseCatalogTest {
    private val dispatcher = StandardTestDispatcher()
    private val logger = RecordingLogger()
    private val catalog =
        LicenseCatalog(RuntimeEnvironment.getApplication(), TestDispatcherProvider(dispatcher), logger)

    @Test
    fun `the bundled texts are found, a missing one is null`() = runTest(dispatcher) {
        assertTrue(catalog.spdxText("Apache-2.0").orEmpty().contains("Apache License"))
        val sqlcipher = LibraryLicense("net.zetetic", "sqlcipher-android", "1", "sqlcipher-android", emptyList())
        assertTrue(catalog.ownText(sqlcipher).orEmpty().contains("ZETETIC LLC"))
        val protobuf = LibraryLicense(
            "androidx.datastore",
            "datastore-preferences-external-protobuf",
            "1",
            "Preferences External Protobuf",
            emptyList()
        )
        assertTrue(catalog.ownText(protobuf).orEmpty().contains("Google Inc."))
        assertNull(catalog.spdxText("WTFPL"))
    }

    @Test
    fun `without a report the list is empty and the failure is logged by type only`() = runTest(dispatcher) {
        assertEquals(emptyList<LibraryLicense>(), catalog.libraries())
        assertEquals("License report not readable (FileNotFoundException)", logger.entries.single().message)
    }
}
