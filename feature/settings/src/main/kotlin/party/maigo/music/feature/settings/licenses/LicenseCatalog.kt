package party.maigo.music.feature.settings.licenses

import android.content.Context
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider

/** One license of a library: its SPDX [identifier] (null for a license known only by its [url]), [name] and [url]. */
@Immutable
data class LibraryLicenseRef(val identifier: String?, val name: String, val url: String?)

/** A library shipped in the app, as the build's license report lists it. */
@Immutable
data class LibraryLicense(
    val groupId: String,
    val artifactId: String,
    val version: String,
    val name: String,
    val licenses: List<LibraryLicenseRef>
) {
    val id: String get() = LicenseIds.library(groupId, artifactId)
    val coordinates: String get() = "$groupId:$artifactId:$version"
}

/** The ids of the license entries: libraries, then the bundled fonts, icons and server logos. */
object LicenseIds {
    const val SORA = "font:sora"
    const val OUTFIT = "font:outfit"
    const val LUCIDE = "icons:lucide"
    const val NAVIDROME = "logo:navidrome"
    const val SUBSONIC = "logo:subsonic"
    const val GONIC = "logo:gonic"
    private const val LIBRARY_PREFIX = "lib:"

    fun library(groupId: String, artifactId: String): String = "$LIBRARY_PREFIX$groupId:$artifactId"

    /** The group and artifact of a library id, or null for any other id. */
    fun libraryOf(id: String): Pair<String, String>? {
        if (!id.startsWith(LIBRARY_PREFIX)) return null
        val parts = id.removePrefix(LIBRARY_PREFIX).split(':')
        return if (parts.size == 2) parts[0] to parts[1] else null
    }
}

/** Where the licenses screens read the libraries and the license texts. */
interface LicenseSource {
    /** The libraries of the build report, sorted by name; empty when the report cannot be read. */
    suspend fun libraries(): List<LibraryLicense>

    /** The library of [id], or null when the report does not list it. */
    suspend fun library(id: String): LibraryLicense? {
        val (group, artifact) = LicenseIds.libraryOf(id) ?: return null
        return libraries().firstOrNull { it.groupId == group && it.artifactId == artifact }
    }

    /** The library's own license notice, kept in the assets when it names its copyright holder, or null. */
    suspend fun ownText(library: LibraryLicense): String?

    /** The text of the SPDX license [identifier], or null when the assets do not keep it. */
    suspend fun spdxText(identifier: String): String?

    /** A text bundled in the assets (fonts and icons keep theirs under `licenses/`), or null when it is missing. */
    suspend fun asset(path: String): String?
}

/**
 * Reads the license report the build bundles (the `app.cash.licensee` Gradle plugin writes
 * `assets/app/cash/licensee/artifacts.json` at compile time; no library runs for it) and the license texts kept in
 * the assets. Everything runs on [DispatcherProvider.io]. A missing or unreadable report gives an empty list,
 * logged by exception type only.
 */
class LicenseCatalog @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : LicenseSource {
    override suspend fun libraries(): List<LibraryLicense> = withContext(dispatchers.io) {
        try {
            parseLicenseReport(readAsset(REPORT))
        } catch (e: IOException) {
            logger.warn(TAG, "License report not readable (${e::class.java.simpleName})")
            emptyList()
        } catch (e: SerializationException) {
            logger.warn(TAG, "License report not readable (${e::class.java.simpleName})")
            emptyList()
        }
    }

    override suspend fun ownText(library: LibraryLicense): String? =
        asset("$LICENSES/artifacts/${library.groupId}/${library.artifactId}.txt")

    override suspend fun spdxText(identifier: String): String? = asset("$LICENSES/spdx/$identifier.txt")

    override suspend fun asset(path: String): String? = withContext(dispatchers.io) { assetOrNull(path) }

    private fun assetOrNull(path: String): String? = try {
        readAsset(path)
    } catch (_: FileNotFoundException) {
        null
    } catch (e: IOException) {
        logger.warn(TAG, "License text not readable (${e::class.java.simpleName})")
        null
    }

    private fun readAsset(path: String): String = context.assets.open(path).bufferedReader().use { it.readText() }

    companion object {
        const val REPORT = "app/cash/licensee/artifacts.json"
        const val LICENSES = "licenses"
        const val SORA_TEXT = "licenses/OFL-Sora.txt"
        const val OUTFIT_TEXT = "licenses/OFL-Outfit.txt"
        const val LUCIDE_TEXT = "licenses/LICENSE-lucide.txt"
        private const val TAG = "LicenseCatalog"
    }
}

@Serializable
private data class ArtifactDto(
    val groupId: String = "",
    val artifactId: String = "",
    val version: String = "",
    val name: String? = null,
    val spdxLicenses: List<SpdxDto> = emptyList(),
    val unknownLicenses: List<UnknownDto> = emptyList()
)

@Serializable
private data class SpdxDto(val identifier: String = "", val name: String = "", val url: String? = null)

@Serializable
private data class UnknownDto(val name: String? = null, val url: String? = null)

private val reportJson = Json { ignoreUnknownKeys = true }

/**
 * The libraries of a licensee `artifacts.json` report, sorted by name (case ignored), then group and artifact. A
 * library without a name shows its artifact id; a license known only by its address shows the address as its name.
 */
fun parseLicenseReport(json: String): List<LibraryLicense> = reportJson.decodeFromString<List<ArtifactDto>>(json)
    .filter { it.groupId.isNotBlank() && it.artifactId.isNotBlank() }
    .map { artifact ->
        LibraryLicense(
            groupId = artifact.groupId,
            artifactId = artifact.artifactId,
            version = artifact.version,
            name = artifact.name?.takeIf { it.isNotBlank() } ?: artifact.artifactId,
            licenses = artifact.spdxLicenses.map { LibraryLicenseRef(it.identifier, it.name, it.url) } +
                artifact.unknownLicenses.map { LibraryLicenseRef(null, it.name ?: it.url.orEmpty(), it.url) }
        )
    }
    .sortedWith(compareBy({ it.name.lowercase() }, { it.groupId }, { it.artifactId }))
