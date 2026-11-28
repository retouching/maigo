package party.maigo.music.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Fixed component sizes of the « Design Rules ». Never hardcode a dimension outside the token files. */
@Immutable
data class MaigoSizes(
    val screenHorizontalPadding: Dp = 18.dp,
    val screenBottomPadding: Dp = 22.dp,
    val brandIcon: Dp = 64.dp,
    val splashIcon: Dp = 110.dp,
    val primaryButtonHeight: Dp = 50.dp,
    val dialogButtonHeight: Dp = 44.dp,
    val rowVerticalPadding: Dp = 12.dp,
    val rowHorizontalPadding: Dp = 18.dp,
    val rowLabelGap: Dp = 3.dp,
    val trackPadding: Dp = 4.dp,
    val tabVerticalPadding: Dp = 7.dp,
    val tabHorizontalPadding: Dp = 16.dp,
    val touchTarget: Dp = 48.dp,
    val divider: Dp = 1.dp,
    val focusOutline: Dp = 2.dp,
    val rowIcon: Dp = 20.dp,
    val topBarIcon: Dp = 22.dp,
    val alertIcon: Dp = 16.dp,
    val inlineStatusIcon: Dp = 15.dp,
    val dialogIcon: Dp = 26.dp,
    val spinner: Dp = 16.dp,
    val spinnerStroke: Dp = 2.dp,
    val alertVerticalPadding: Dp = 12.dp,
    val alertHorizontalPadding: Dp = 14.dp,
    val dialogVerticalPadding: Dp = 24.dp,
    val dialogHorizontalPadding: Dp = 22.dp,
    val loaderBarWidth: Dp = 120.dp,
    val loaderBarHeight: Dp = 4.dp,
    val loaderBarGap: Dp = 32.dp
)
