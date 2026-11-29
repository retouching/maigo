package party.maigo.music.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val VIEWPORT = 24f
private const val STROKE_WIDTH = 2f

/** Lucide icons (ISC license, see assets/licenses/LICENSE-lucide.txt): 24 viewport, 2 stroke, round caps and joins. */
object MaigoIcons {
    val Eye: ImageVector by lazy {
        lucide(
            "Eye",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0"
        )
    }

    val EyeOff: ImageVector by lazy {
        lucide(
            "EyeOff",
            "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
            "M14.084 14.158a3 3 0 0 1-4.242-4.242",
            "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
            "m2 2 20 20"
        )
    }

    val CircleAlert: ImageVector by lazy {
        lucide("CircleAlert", CIRCLE_R10, "M12 8v4", "M12 16h.01")
    }

    val LockOpen: ImageVector by lazy {
        lucide(
            "LockOpen",
            "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z",
            "M7 11V7a5 5 0 0 1 9.9-1"
        )
    }

    val CircleCheck: ImageVector by lazy {
        lucide("CircleCheck", CIRCLE_R10, "m9 12 2 2 4-4")
    }

    val WifiOff: ImageVector by lazy {
        lucide(
            "WifiOff",
            "M12 20h.01",
            "M8.5 16.429a5 5 0 0 1 7 0",
            "M5 12.859a10 10 0 0 1 5.17-2.69",
            "M19 12.859a10 10 0 0 0-2.007-1.523",
            "M2 8.82a15 15 0 0 1 4.177-2.643",
            "M22 8.82a15 15 0 0 0-11.288-3.764",
            "m2 2 20 20"
        )
    }

    val ServerOff: ImageVector by lazy {
        lucide(
            "ServerOff",
            "M5 4h14a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
            "M3 15.5V15a2 2 0 0 1 2-2h7",
            "M7 7.5h.01",
            "M7 17.5h.01",
            "m16 15 5 5",
            "m21 15-5 5"
        )
    }

    val Disc: ImageVector by lazy {
        lucide("Disc", CIRCLE_R10, "M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    }

    val X: ImageVector by lazy {
        lucide("X", "M18 6 6 18", "m6 6 12 12")
    }

    val Check: ImageVector by lazy {
        lucide("Check", "M20 6 9 17l-5-5")
    }

    val House: ImageVector by lazy {
        lucide(
            "House",
            "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
            "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
        )
    }

    val Heart: ImageVector by lazy {
        lucide(
            "Heart",
            "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 " +
                "5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5"
        )
    }

    val ArrowLeft: ImageVector by lazy {
        lucide("ArrowLeft", "m12 19-7-7 7-7", "M19 12H5")
    }
}

private const val CIRCLE_R10 = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0"

private fun lucide(name: String, vararg paths: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = VIEWPORT,
    viewportHeight = VIEWPORT
).apply {
    paths.forEach { data ->
        addPath(
            pathData = addPathNodes(data),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
}.build()
