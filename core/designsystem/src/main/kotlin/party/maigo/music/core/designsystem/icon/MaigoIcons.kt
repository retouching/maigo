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

    val Search: ImageVector by lazy { lucide("Search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "m20 20-3.5-3.5") }

    val Library: ImageVector by lazy { lucide("Library", "M4 4v16M9 4v16M14 4l6 16") }

    val Settings: ImageVector by lazy {
        lucide(
            "Settings",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 " +
                "0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19" +
                ".4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.65 1.65 0 0 0 4" +
                ".68 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.6" +
                "5 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06A1.65 1.65 0 0 0 9 4.68a1.65" +
                " 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1." +
                "82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06A1.65 1.65 0 0 0 19.4 9a1.65 1.65 0 0 " +
                "0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"
        )
    }

    val Shuffle: ImageVector by lazy {
        lucide(
            "Shuffle",
            "m18 14 4 4-4 4",
            "m18 2 4 4-4 4",
            "M2 18h1.97a4 4 0 0 0 3.3-1.7l5.45-8.6a4 4 0 0 1 3.3-1.7H22",
            "M2 6h1.97a4 4 0 0 1 3.37 1.84",
            "M22 18h-6.04a4 4 0 0 1-3.3-1.84"
        )
    }

    val Play: ImageVector by lazy { lucide("Play", "M7 4.5v15l12-7.5z", filled = true) }

    /** Outlined play triangle, for « Play » in menus (the filled one is the round play button). */
    val PlayOutline: ImageVector by lazy { lucide("PlayOutline", "M7 4.5v15l12-7.5z") }

    val Download: ImageVector by lazy {
        lucide("Download", "M12 15V3", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "m7 10 5 5 5-5")
    }

    val MoreHorizontal: ImageVector by lazy {
        lucide(
            "MoreHorizontal",
            "M3.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
            "M10.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
            "M17.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
            filled = true
        )
    }

    val Pin: ImageVector by lazy {
        lucide(
            "Pin",
            "M12 17v5",
            "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 " +
                "0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 " +
                "1 1z"
        )
    }

    val PinOff: ImageVector by lazy {
        lucide(
            "PinOff",
            "M12 17v5",
            "M15 9.34V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H7.89",
            "m2 2 20 20",
            "M9 9v1.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h11"
        )
    }

    val User: ImageVector by lazy { lucide("User", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M4 21a8 8 0 0 1 16 0") }

    val Clock: ImageVector by lazy { lucide("Clock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M12 7v5l3 2") }

    val Sliders: ImageVector by lazy {
        lucide(
            "Sliders",
            "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0",
            "M14 6a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
            "M8 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
            "M16 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0"
        )
    }

    val ArrowUpDown: ImageVector by lazy {
        lucide("ArrowUpDown", "m21 16-4 4-4-4", "M17 20V4", "m3 8 4-4 4 4", "M7 4v16")
    }

    val LayoutGrid: ImageVector by lazy {
        lucide(
            "LayoutGrid",
            "M4.5 3h4A1.5 1.5 0 0 1 10 4.5v4A1.5 1.5 0 0 1 8.5 10h-4A1.5 1.5 0 0 1 3 8.5v-4A1.5 1.5 0 0 1 4.5 3z",
            "M15.5 3h4A1.5 1.5 0 0 1 21 4.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 14 8.5v-4A1.5 1.5 0 0 1 " +
                "15.5 3z",
            "M4.5 14h4A1.5 1.5 0 0 1 10 15.5v4A1.5 1.5 0 0 1 8.5 21h-4A1.5 1.5 0 0 1 3 19.5v-4A1.5 1.5 0 0 1 " +
                "4.5 14z",
            "M15.5 14h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 1 " +
                "1.5-1.5z"
        )
    }

    val List: ImageVector by lazy { lucide("List", "M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01") }

    val ChevronRight: ImageVector by lazy { lucide("ChevronRight", "m9 18 6-6-6-6") }

    val ExternalLink: ImageVector by lazy {
        lucide(
            "ExternalLink",
            "M15 3h6v6",
            "M10 14 21 3",
            "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"
        )
    }

    val Server: ImageVector by lazy {
        lucide(
            "Server",
            "M4 2h16a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z",
            "M4 14h16a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2z",
            "M6 6h.01M6 18h.01"
        )
    }

    val HardDrive: ImageVector by lazy {
        lucide(
            "HardDrive",
            "M22 12H2",
            "M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 " +
                "1.11z",
            "M6 16h.01M10 16h.01"
        )
    }

    val Info: ImageVector by lazy { lucide("Info", CIRCLE_R10, "M12 16v-4M12 8h.01") }

    val Image: ImageVector by lazy {
        lucide(
            "Image",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M7 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
            "m21 15-3.1-3.1a2 2 0 0 0-2.8 0L6 21"
        )
    }

    val Database: ImageVector by lazy {
        lucide(
            "Database",
            "M3 5a9 3 0 1 0 18 0a9 3 0 1 0-18 0",
            "M3 5v14a9 3 0 0 0 18 0V5",
            "M3 12a9 3 0 0 0 18 0"
        )
    }

    val Music: ImageVector by lazy {
        lucide(
            "Music",
            "M9 18V5l12-2v13",
            "M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M15 16a3 3 0 1 0 6 0a3 3 0 1 0-6 0"
        )
    }

    /** « Play next »: lines with a play triangle. */
    val ListPlus: ImageVector by lazy {
        lucide("ListPlus", "M16 5H3", "M11 12H3", "M11 19H3", "m15 11 6 4-6 4z")
    }

    /** « Add to the queue »: lines with a plus. */
    val ListEnd: ImageVector by lazy {
        lucide("ListEnd", "M11 12H3M16 6H3M16 18H3M18 9v6M21 12h-6")
    }

    val LogOut: ImageVector by lazy {
        lucide("LogOut", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "m16 17 5-5-5-5", "M21 12H9")
    }

    val Trash: ImageVector by lazy {
        lucide(
            "Trash",
            "M3 6h18",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"
        )
    }

    val Globe: ImageVector by lazy {
        lucide("Globe", CIRCLE_R10, "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20", "M2 12h20")
    }

    val Tag: ImageVector by lazy {
        lucide(
            "Tag",
            "M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704 8.704a2.426 2.426 " +
                "0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z",
            "M7 7.5a.5.5 0 1 0 1 0a.5.5 0 1 0-1 0"
        )
    }

    val Code: ImageVector by lazy { lucide("Code", "m16 18 6-6-6-6", "m8 6-6 6 6 6") }

    val Scale: ImageVector by lazy {
        lucide(
            "Scale",
            "m16 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z",
            "m2 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z",
            "M7 21h10M12 3v18M3 7h2c2 0 5-1 7-2 2 1 5 2 7 2h2"
        )
    }

    val FileText: ImageVector by lazy {
        lucide(
            "FileText",
            "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7z",
            "M14 2v4a2 2 0 0 0 2 2h4",
            "M10 13h4M10 17h4"
        )
    }

    val HeartFilled: ImageVector by lazy {
        lucide(
            "HeartFilled",
            "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 " +
                "5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
            filled = true
        )
    }
}

private const val CIRCLE_R10 = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0"

private fun lucide(name: String, vararg paths: String, filled: Boolean = false): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = VIEWPORT,
    viewportHeight = VIEWPORT
).apply {
    paths.forEach { data ->
        addPath(
            pathData = addPathNodes(data),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
}.build()
