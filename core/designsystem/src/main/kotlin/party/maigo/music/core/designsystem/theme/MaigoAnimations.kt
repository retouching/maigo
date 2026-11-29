package party.maigo.music.core.designsystem.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private fun animationsOn(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/**
 * False when the system « Remove animations » setting is on (see [rememberAnimationsEnabled]). Provided once by
 * [MaigoTheme], so components read it for free instead of each observing the setting. True without the theme.
 */
val LocalAnimationsEnabled = compositionLocalOf { true }

/**
 * False when the system « Remove animations » setting (animator duration scale 0) is on. Components skip their
 * non-essential motion then. A [ContentObserver] keeps it current: toggling the setting while the screen is
 * shown recomposes the callers.
 */
@Composable
internal fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val enabled = remember(resolver) { mutableStateOf(animationsOn(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled.value = animationsOn(resolver)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled.value
}
