package party.maigo.music.core.network

import javax.inject.Inject
import javax.inject.Singleton
import party.maigo.music.core.common.AppInfo

/** Single source of truth for the `User-Agent` header of every HTTP request the app sends. */
@Singleton
class UserAgent @Inject constructor(private val appInfo: AppInfo) {
    /**
     * Form for a registered server. [name] and [version] name the HTTP stack that really sends the
     * request, for example `okhttp` and its version.
     */
    fun full(name: String, version: String): String = "maigo/${appInfo.versionName}+${appInfo.versionCode} " +
        "(Android ${appInfo.androidRelease}; API ${appInfo.sdkInt}; ${appInfo.buildType}) $name/$version"

    /**
     * Form for any other destination: major and minor version only, no device or build detail. Only the
     * leading digits count (`1.2.3-rc1` gives `1.2`, `1` gives `1.0`); a version without digits gives `0.0`.
     */
    fun short(): String {
        val match = MAJOR_MINOR.find(appInfo.versionName)
        val major = match?.groupValues?.get(1)?.takeIf { it.isNotEmpty() } ?: "0"
        val minor = match?.groupValues?.get(2)?.takeIf { it.isNotEmpty() } ?: "0"
        return "maigo/$major.$minor (Android)"
    }

    private companion object {
        val MAJOR_MINOR = Regex("""^(\d+)(?:\.(\d+))?""")
    }
}
