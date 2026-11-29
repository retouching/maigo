package party.maigo.music.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/** Corner radii of the « Design Rules ». */
@Immutable
data class MaigoShapes(
    /** Buttons, tabs and tab track. */
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
    val dialog: RoundedCornerShape = RoundedCornerShape(28.dp),
    /** Grouped field card and list card. */
    val card: RoundedCornerShape = RoundedCornerShape(22.dp),
    /** Alerts and popovers. */
    val alert: RoundedCornerShape = RoundedCornerShape(16.dp),
    /** Quick-access tiles. */
    val tile: RoundedCornerShape = RoundedCornerShape(8.dp),
    /** Inline error line and album covers. */
    val line: RoundedCornerShape = RoundedCornerShape(12.dp),
    /** Bottom sheet: rounded at the top only. */
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    /** Bottom sheet handle. */
    val handle: RoundedCornerShape = RoundedCornerShape(2.dp)
)
