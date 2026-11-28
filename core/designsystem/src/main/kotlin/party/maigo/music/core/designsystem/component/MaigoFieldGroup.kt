package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val LOCKED_ALPHA = 0.5f

/** Related fields stacked in one `surface` card, separated by 1dp dividers. */
@Composable
fun MaigoFieldGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    MaigoDividedColumn(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaigoTheme.shapes.card)
            .background(MaigoTheme.colors.surface),
        content = content
    )
}

/**
 * One editable row of a [MaigoFieldGroup]: label above the value. A non-null [errorMessage] turns the label
 * `error` and is exposed to accessibility services; show the visible message once under the card with
 * [MaigoFieldError]. A disabled row is locked and drops to 50% opacity. A password row hides its characters
 * unless [passwordVisible] is true. A non-null [autofill] tells password managers what the field holds
 * (`ContentType.Username`, `ContentType.Password`); leave it null for fields they must ignore.
 */
@Composable
fun MaigoFieldRow(
    label: String,
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    errorMessage: String? = null,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    autofill: ContentType? = null,
    passwordVisible: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaigoTheme.colors
    val typography = MaigoTheme.typography
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val labelColor = when {
        errorMessage != null -> colors.error
        focused -> colors.primary
        else -> colors.label
    }
    val trailingInset = (sizes.touchTarget - sizes.rowIcon) / 2
    val endPadding = if (trailing != null) sizes.rowHorizontalPadding - trailingInset else sizes.rowHorizontalPadding
    val fieldModifier = Modifier
        .semantics(mergeDescendants = true) {
            if (errorMessage != null) error(errorMessage)
            autofill?.let { contentType = it }
        }
    val textStyle = typography.bodyLarge.copy(color = colors.text)
    val decorator = TextFieldDecorator { innerTextField ->
        Column(Modifier.padding(vertical = sizes.rowVerticalPadding)) {
            Text(text = label, style = typography.labelSmall, color = labelColor)
            Spacer(Modifier.height(sizes.rowLabelGap))
            Box {
                if (state.text.isEmpty() && placeholder != null) {
                    Text(text = placeholder, style = typography.bodyLarge, color = colors.placeholder)
                }
                innerTextField()
            }
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else LOCKED_ALPHA)
            .padding(start = sizes.rowHorizontalPadding, end = endPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s8)
    ) {
        if (isPassword) {
            BasicSecureTextField(
                state = state,
                modifier = fieldModifier.weight(1f),
                enabled = enabled,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                interactionSource = interactionSource,
                cursorBrush = SolidColor(colors.primary),
                decorator = decorator,
                textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden
            )
        } else {
            BasicTextField(
                state = state,
                modifier = fieldModifier.weight(1f),
                enabled = enabled,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = interactionSource,
                cursorBrush = SolidColor(colors.primary),
                decorator = decorator
            )
        }
        trailing?.invoke()
    }
}

/** Field error message, 8dp under the card and indented 18dp. Announced politely. */
@Composable
fun MaigoFieldError(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaigoTheme.typography.bodySmall,
        color = MaigoTheme.colors.error,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = MaigoTheme.sizes.rowHorizontalPadding, top = MaigoTheme.spacing.s8)
            .semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** Eye toggle for password rows. */
@Composable
fun MaigoPasswordVisibilityButton(
    visible: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    MaigoIconButton(
        imageVector = if (visible) MaigoIcons.EyeOff else MaigoIcons.Eye,
        contentDescription = stringResource(
            if (visible) R.string.maigo_hide_password else R.string.maigo_show_password
        ),
        onClick = onToggle,
        modifier = modifier,
        enabled = enabled
    )
}
