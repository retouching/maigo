package party.maigo.music.core.designsystem

import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.transitionFactory
import coil3.size.Size
import coil3.transition.CrossfadeTransition
import coil3.transition.Transition
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.COVER_FADE_MILLIS
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(DelicateCoilApi::class)
class MaigoCoverTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val placeholder = CoverPlaceholder(start = Color(0xFFFF0000), end = Color(0xFF0000FF))

    private fun show(model: Any?) = composeRule.setContent {
        MaigoTheme {
            MaigoCover(
                model = model,
                placeholder = placeholder,
                shape = RectangleShape,
                size = 48.dp,
                modifier = Modifier.testTag(TAG)
            )
        }
    }

    private fun assertGradientShown() {
        val image = composeRule.onNodeWithTag(TAG).captureToImage()
        val topLeft = image.toPixelMap()[1, 1]
        val bottomRight = image.toPixelMap()[image.width - 2, image.height - 2]
        assertTrue("top left is the start color", close(topLeft, placeholder.start))
        assertTrue("bottom right is the end color", close(bottomRight, placeholder.end))
    }

    private fun close(actual: Color, expected: Color): Boolean = listOf(
        actual.red - expected.red,
        actual.green - expected.green,
        actual.blue - expected.blue
    ).all { abs(it) < TOLERANCE }

    @Test
    fun `the placeholder gradient is shown without an image`() {
        show(null)

        composeRule.onNodeWithTag(TAG).assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        assertGradientShown()
    }

    @Test
    fun `the placeholder stays when the image cannot load`() {
        show(Any())
        composeRule.waitForIdle()

        assertGradientShown()
    }

    @Test
    fun `the cover has no content description`() {
        show(null)

        composeRule.onNodeWithTag(TAG)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }

    @Test
    fun `the image is requested at the displayed size in pixels`() {
        val sizes = CopyOnWriteArrayList<Size>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components { add(SizeRecorder(sizes)) }
                .build()
        )
        try {
            composeRule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f)) {
                    MaigoTheme { MaigoCover("cover", placeholder, RectangleShape, 48.dp) }
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000) { sizes.isNotEmpty() }

            assertEquals(Size(96, 96), sizes.first())
        } finally {
            SingletonImageLoader.reset()
        }
    }

    @Test
    fun `a zero size still requests one pixel`() {
        val sizes = CopyOnWriteArrayList<Size>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components { add(SizeRecorder(sizes)) }
                .build()
        )
        try {
            composeRule.setContent { MaigoTheme { MaigoCover("cover", placeholder, RectangleShape, 0.dp) } }
            composeRule.waitUntil(timeoutMillis = 5_000) { sizes.isNotEmpty() }

            assertEquals(Size(1, 1), sizes.first())
        } finally {
            SingletonImageLoader.reset()
        }
    }

    private fun recordFactories(animatorScale: Float): List<Transition.Factory> {
        val factories = CopyOnWriteArrayList<Transition.Factory>()
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            animatorScale
        )
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components { add(FactoryRecorder(factories)) }
                .build()
        )
        try {
            composeRule.setContent { MaigoTheme { MaigoCover("cover", placeholder, RectangleShape, 48.dp) } }
            composeRule.waitUntil(timeoutMillis = 5_000) { factories.isNotEmpty() }
        } finally {
            SingletonImageLoader.reset()
        }
        return factories
    }

    @Test
    fun `the image fades in over 150ms when animations are on`() {
        val factory = recordFactories(animatorScale = 1f).first()

        assertTrue(factory is CrossfadeTransition.Factory)
        assertEquals(COVER_FADE_MILLIS, (factory as CrossfadeTransition.Factory).durationMillis)
        assertEquals(150, COVER_FADE_MILLIS)
    }

    @Test
    fun `the image does not fade when the animations local is false`() {
        val factories = CopyOnWriteArrayList<Transition.Factory>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components { add(FactoryRecorder(factories)) }
                .build()
        )
        try {
            composeRule.setContent {
                MaigoTheme {
                    CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                        MaigoCover("cover", placeholder, RectangleShape, 48.dp)
                    }
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000) { factories.isNotEmpty() }
        } finally {
            SingletonImageLoader.reset()
        }

        assertEquals(Transition.Factory.NONE, factories.first())
    }

    @Test
    fun `the image does not fade when animations are removed`() {
        val factory = recordFactories(animatorScale = 0f).first()

        assertEquals(Transition.Factory.NONE, factory)
    }

    private class FactoryRecorder(private val factories: MutableList<Transition.Factory>) : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            factories += chain.request.transitionFactory
            return chain.proceed()
        }
    }

    /** Records the size every request reaches the engine with. */
    private class SizeRecorder(private val sizes: MutableList<Size>) : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            sizes += chain.size
            return chain.proceed()
        }
    }

    private companion object {
        const val TAG = "cover"
        const val TOLERANCE = 0.2f
    }
}
