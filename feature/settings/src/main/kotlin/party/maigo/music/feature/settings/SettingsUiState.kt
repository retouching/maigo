package party.maigo.music.feature.settings

import androidx.compose.runtime.Immutable
import java.util.Locale
import party.maigo.music.core.model.settings.ServerBrand
import party.maigo.music.core.model.settings.SettingsServer

/**
 * The server as the page shows it. [typeAndVersion] is « Navidrome 0.58 » (blank when the server reported neither);
 * [address] and [username] are blank when the credentials could not be read, and their rows are then hidden. Never
 * log them: [toString] prints the brand only.
 */
@Immutable
data class SettingsServerUi(
    val id: String,
    val name: String,
    val brand: ServerBrand,
    val typeAndVersion: String,
    val address: String,
    val username: String
) {
    /** The line under the name: « Navidrome 0.58, alice », either part left out when blank. */
    val line: String get() = listOf(typeAndVersion, username).filter { it.isNotBlank() }.joinToString(", ")

    override fun toString(): String = "SettingsServerUi(brand=$brand)"
}

/** What the cache takes, in bytes; null while unknown (not measured yet, or the measure failed). */
@Immutable
data class StorageUi(val coversBytes: Long? = null, val dataBytes: Long? = null) {
    val totalBytes: Long? get() = if (coversBytes != null && dataBytes != null) coversBytes + dataBytes else null
}

/** The confirmation on screen. */
enum class SettingsDialog { SignOut, ClearCache }

/** An action that failed, shown in the error notification with a retry. */
enum class SettingsError { ClearCache, SignOut }

/**
 * The settings page. [focus] is the row a search result asked for: the page scrolls to it and lights it, then sends
 * [SettingsAction.FocusShown] with [focusKey], which empties [focus], so coming back to the page (from the licenses,
 * a rotation) neither scrolls nor lights again.
 */
@Immutable
data class SettingsUiState(
    val server: SettingsServerUi? = null,
    val storage: StorageUi = StorageUi(),
    val version: String = "",
    val versionCode: Int = 0,
    val dialog: SettingsDialog? = null,
    val clearing: Boolean = false,
    val signingOut: Boolean = false,
    val error: SettingsError? = null,
    val focus: String? = null,
    val focusKey: Int = 0
)

sealed interface SettingsAction {
    /** The screen started: the sizes are measured again. */
    data object Opened : SettingsAction

    data object RequestSignOut : SettingsAction

    data object RequestClearCache : SettingsAction

    data object ConfirmDialog : SettingsAction

    data object DismissDialog : SettingsAction

    data object RetryError : SettingsAction

    data object DismissError : SettingsAction

    /** The focus of [focusKey] was scrolled to and its highlight ran: it is forgotten (a newer focus is kept). */
    data class FocusShown(val focusKey: Int) : SettingsAction
}

/** The settings server as the page shows it. */
fun SettingsServer.toUi(): SettingsServerUi = SettingsServerUi(
    id = id,
    name = name,
    brand = brand,
    typeAndVersion = listOfNotNull(typeName(), version?.takeIf { it.isNotBlank() }).joinToString(" "),
    address = address,
    username = username
)

/**
 * The type as written by its project for the known brands, the reported type with a capital otherwise (« Airsonic »),
 * « Subsonic » for a Subsonic server that reported no type, nothing for an unknown server without a type.
 */
private fun SettingsServer.typeName(): String? = when (brand) {
    ServerBrand.Navidrome -> "Navidrome"
    ServerBrand.Subsonic -> "Subsonic"
    ServerBrand.Gonic -> "Gonic"
    ServerBrand.Unknown -> typeLabel?.trim()?.takeIf { it.isNotEmpty() }
        ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
}
