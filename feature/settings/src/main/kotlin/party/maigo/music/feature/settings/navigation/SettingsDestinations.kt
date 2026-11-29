package party.maigo.music.feature.settings.navigation

import kotlinx.serialization.Serializable

/**
 * The settings page. [focus] is the id of a row ([party.maigo.music.feature.settings.SettingIds]) to scroll to and
 * light once, or null.
 */
@Serializable
data class SettingsDestination(val focus: String? = null) {
    companion object {
        /** The saved state key of [focus] (a route argument): the view model reads the row to show from it. */
        const val FOCUS = "focus"
    }
}

/** The settings search, opened by the magnifier of the jump row. */
@Serializable
data object SettingsSearchDestination

/** The open source licenses, opened from the About section. */
@Serializable
data object LicensesDestination

/** The full text of one license of the list, by [id] (see [party.maigo.music.feature.settings.licenses.LicenseIds]). */
@Serializable
data class LicenseDestination(val id: String)
