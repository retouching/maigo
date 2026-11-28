package party.maigo.music.core.common

/** Build and platform facts the app may disclose in its User-Agent. Provided by `:app`. */
data class AppInfo(
    val versionName: String,
    val versionCode: Int,
    val androidRelease: String,
    val sdkInt: Int,
    val buildType: String
)
