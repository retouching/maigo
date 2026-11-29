package party.maigo.music.core.designsystem.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val SEARCH_FIELD_TAG = "search-field"
internal const val SEARCH_BAR_TAG = "search-bar"
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private const val BAR_SEGMENT = 0.3f
private const val BAR_MILLIS = 1600
private const val CLEAR_ICON_DP = 18

/**
 * Search field (validated mockups 6.1 and 9.4, class `.sf`): a `surface` pill, 44dp high, a 20dp magnifier, the text
 * (14sp `text`) or the [placeholder] (`placeholder` color), and a 36dp cross (`textSecondary`, 48dp to touch,
 * announced « Clear ») that appears only while there is text and empties it. The keyboard action is « Search »:
 * the keyboard hides, then [onSearch] runs. The placeholder is drawn inside the text field node (its accessible name).
 * While [busy] (a server call is running) a 2dp `primary` bar slides along the bottom edge, 18dp in
 * from both sides, a still segment when the system « Remove animations » setting is on.
 */
@Composable
fun MaigoSearchField(
    state: TextFieldState,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val empty = state.text.isEmpty()
    val decorator = TextFieldDecorator { innerTextField ->
        Box(contentAlignment = Alignment.CenterStart) {
            if (empty) {
                Text(
                    text = placeholder,
                    style = MaigoTheme.typography.bodyLarge,
                    color = colors.placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            innerTextField()
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(sizes.searchHeight)
            .testTag(SEARCH_FIELD_TAG)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(sizes.searchHeight)
                .clip(MaigoTheme.shapes.pill)
                .background(colors.surface)
                .padding(start = sizes.searchStartPadding),
            horizontalArrangement = Arrangement.spacedBy(sizes.searchGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = MaigoIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(sizes.rowIcon),
                tint = if (empty) colors.placeholder else colors.textSecondary
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    state = state,
                    modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaigoTheme.typography.bodyLarge.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = {
                        keyboard?.hide()
                        onSearch()
                    },
                    decorator = decorator
                )
            }
            if (!empty) {
                ClearCross { state.clearText() }
            }
        }
        if (busy) {
            BusyBar(Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun ClearCross(onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        // The whole 48dp touch area stays inside the field; the icon centre is 24dp from the end (mockup: 22dp).
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(sizes.searchClearBox)
            .clip(CircleShape)
            .maigoFocusRing(interactionSource, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MaigoIcons.X,
            contentDescription = stringResource(R.string.maigo_clear),
            modifier = Modifier.size(CLEAR_ICON_DP.dp),
            tint = MaigoTheme.colors.textSecondary
        )
    }
}

@Composable
private fun BusyBar(modifier: Modifier) {
    val sizes = MaigoTheme.sizes
    val animations = LocalAnimationsEnabled.current
    val loading = stringResource(R.string.maigo_loading)
    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = sizes.searchBarInset)
            .fillMaxWidth()
            .height(sizes.searchBarHeight)
            .testTag(SEARCH_BAR_TAG)
            .semantics {
                contentDescription = loading
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            }
    ) {
        val segment = maxWidth * BAR_SEGMENT
        val progress = if (animations) {
            val transition = rememberInfiniteTransition(label = "search-bar")
            val animated by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(BAR_MILLIS, easing = EaseInOut), RepeatMode.Reverse),
                label = "search-bar-position"
            )
            animated
        } else {
            0f
        }
        Box(
            Modifier
                .offset(x = (maxWidth - segment) * progress)
                .width(segment)
                .height(sizes.searchBarHeight)
                .background(MaigoTheme.colors.primary)
        )
    }
}
