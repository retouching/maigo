package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** 2dp `primary` outline shown while the control has keyboard or D-pad focus. */
@Composable
internal fun Modifier.maigoFocusRing(interactionSource: InteractionSource, shape: Shape): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    return if (focused) border(MaigoTheme.sizes.focusOutline, MaigoTheme.colors.primary, shape) else this
}
