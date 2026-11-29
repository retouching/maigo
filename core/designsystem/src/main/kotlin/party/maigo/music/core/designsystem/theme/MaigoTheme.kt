package party.maigo.music.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalMaigoColors = staticCompositionLocalOf { MaigoColors() }
private val LocalMaigoTypography = staticCompositionLocalOf { MaigoTypography() }
private val LocalMaigoSpacing = staticCompositionLocalOf { MaigoSpacing() }
private val LocalMaigoSizes = staticCompositionLocalOf { MaigoSizes() }
private val LocalMaigoShapes = staticCompositionLocalOf { MaigoShapes() }

/** Accessors for the maigo design tokens. */
object MaigoTheme {
    val colors: MaigoColors
        @Composable @ReadOnlyComposable
        get() = LocalMaigoColors.current
    val typography: MaigoTypography
        @Composable @ReadOnlyComposable
        get() = LocalMaigoTypography.current
    val spacing: MaigoSpacing
        @Composable @ReadOnlyComposable
        get() = LocalMaigoSpacing.current
    val sizes: MaigoSizes
        @Composable @ReadOnlyComposable
        get() = LocalMaigoSizes.current
    val shapes: MaigoShapes
        @Composable @ReadOnlyComposable
        get() = LocalMaigoShapes.current
}

/** Dark-only, flat, no dynamic color. */
@Composable
fun MaigoTheme(content: @Composable () -> Unit) {
    val colors = MaigoColors()
    val typography = MaigoTypography()
    val shapes = MaigoShapes()
    val materialColors = remember(colors) { colors.toColorScheme() }
    val materialTypography = remember(typography) { typography.toMaterial() }
    val materialShapes = remember(shapes) { shapes.toMaterial() }
    val animationsEnabled = rememberAnimationsEnabled()
    CompositionLocalProvider(
        LocalAnimationsEnabled provides animationsEnabled,
        LocalMaigoColors provides colors,
        LocalMaigoTypography provides typography,
        LocalMaigoSpacing provides MaigoSpacing(),
        LocalMaigoSizes provides MaigoSizes(),
        LocalMaigoShapes provides shapes,
        LocalContentColor provides colors.text
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = materialTypography,
            shapes = materialShapes
        ) {
            ProvideTextStyle(typography.bodyLarge, content)
        }
    }
}

private fun MaigoColors.toColorScheme(): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = surfaceHigh,
    onPrimaryContainer = text,
    secondary = primary,
    onSecondary = onPrimary,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = textSecondary,
    surfaceTint = Color.Transparent,
    error = error,
    onError = onPrimary,
    errorContainer = errorSurface,
    onErrorContainer = error,
    outline = divider,
    outlineVariant = divider,
    scrim = scrim,
    surfaceBright = surfaceHigh,
    surfaceDim = background,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHigh
)

private fun MaigoTypography.toMaterial(): Typography = Typography(
    displayLarge = displaySmall,
    displayMedium = displaySmall,
    displaySmall = displaySmall,
    headlineLarge = headlineSmall,
    headlineMedium = headlineSmall,
    headlineSmall = headlineSmall,
    titleLarge = titleLarge,
    titleMedium = titleLarge,
    titleSmall = titleLarge,
    bodyLarge = bodyLarge,
    bodyMedium = bodyMedium,
    bodySmall = bodySmall,
    labelLarge = labelLarge,
    labelMedium = labelLarge,
    labelSmall = labelSmall
)

private fun MaigoShapes.toMaterial(): Shapes = Shapes(
    small = pill,
    medium = alert,
    large = card,
    extraLarge = dialog
)
