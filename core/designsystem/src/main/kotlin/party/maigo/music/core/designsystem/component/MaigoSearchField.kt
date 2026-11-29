package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val SEARCH_FIELD_TAG = "search-field"
private const val CLEAR_ICON_DP = 18

/**
 * Search field (validated mockups 6.1 and 9.4, class `.sf`): a `surface` pill, 44dp high, a 20dp magnifier, the text
 * (14sp `text`) or the [placeholder] (`placeholder` color), and a 36dp cross (`textSecondary`, 48dp to touch,
 * announced « Clear ») that appears only while there is text and empties it. The keyboard action is « Search »:
 * the keyboard hides, then [onSearch] runs. The placeholder is drawn inside the text field node (its accessible name).
 * While [busy] (a server call is running) a [MaigoLoadingBar] slides along the bottom edge, 18dp in
 * from both sides, a still segment when the system « Remove animations » setting is on. A [focusRequester] is attached
 * to the text itself, so a screen can open with the keyboard up (the settings search).
 */
@Composable
fun MaigoSearchField(
    state: TextFieldState,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    focusRequester: FocusRequester? = null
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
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
            MaigoLoadingBar(Modifier.align(Alignment.BottomStart))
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
