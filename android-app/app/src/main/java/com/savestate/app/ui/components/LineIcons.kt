package com.savestate.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The line drawings of the desktop 4.0 (`gui_components/lineIcons.tsx`): one color, on a grid of
 * 20 x 20 with lines 1.5 thick. A new drawing goes there and here, with the same path.
 */
object LineIcons {
    val Controller: ImageVector by lazy {
        lines(
            "M5.8 4.75h8.4c1.8 0 2.9 1.1 3.25 2.9l.95 5.3c.45 2.7-2.4 3.7-3.8 1.8L13 12.5H7l-1.6 2.25c-1.4 1.9-4.25.9-3.8-1.8l.95-5.3C2.9 5.85 4 4.75 5.8 4.75ZM7 7.25v3M5.5 8.75h3",
            filled = "M12 8.7a1 1 0 1 0 0 2 1 1 0 0 0 0-2ZM14.2 6.7a1 1 0 1 0 0 2 1 1 0 0 0 0-2Z"
        )
    }
    val Settings: ImageVector by lazy {
        lines(
            "M8.14 3.93L8.28 1.93A8.25 8.25 0 0 1 11.72 1.93L11.86 3.93A6.35 6.35 0 0 1 14.33 5.36L16.13 4.48A8.25 8.25 0 0 1 17.85 7.45L16.19 8.57A6.35 6.35 0 0 1 16.19 11.43L17.85 12.55A8.25 8.25 0 0 1 16.13 15.52L14.33 14.64A6.35 6.35 0 0 1 11.86 16.07L11.72 18.07A8.25 8.25 0 0 1 8.28 18.07L8.14 16.07A6.35 6.35 0 0 1 5.67 14.64L3.87 15.52A8.25 8.25 0 0 1 2.15 12.55L3.81 11.43A6.35 6.35 0 0 1 3.81 8.57L2.15 7.45A8.25 8.25 0 0 1 3.87 4.48L5.67 5.36A6.35 6.35 0 0 1 8.14 3.93ZM10 7.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5Z"
        )
    }
    val Sun: ImageVector by lazy {
        lines(
            "M10 6.8a3.2 3.2 0 1 0 0 6.4 3.2 3.2 0 0 0 0-6.4ZM15.6 10L17 10M13.96 13.96L14.95 14.95M10 15.6L10 17M6.04 13.96L5.05 14.95M4.4 10L3 10M6.04 6.04L5.05 5.05M10 4.4L10 3M13.96 6.04L14.95 5.05"
        )
    }
    val Moon: ImageVector by lazy {
        lines(
            "M16.5 11.7A6.9 6.9 0 1 1 8.3 3.5 5.5 5.5 0 0 0 16.5 11.7Z"
        )
    }
    val Backup: ImageVector by lazy {
        lines(
            "M3.5 5A1.5 1.5 0 0 1 5 3.5h8.2l3.3 3.3V15a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 15ZM7 3.5V7h5V3.5M6.5 16.5V11h7v5.5"
        )
    }
    val Restore: ImageVector by lazy {
        lines(
            "M3.4 3.8v3.7h3.7M3.7 7.5a6.8 6.8 0 1 1-.4 3.6M10 6.6V10l2.6 1.6"
        )
    }
    val ManageBackups: ImageVector by lazy {
        lines(
            "M5.25 2.75h9.5A1.25 1.25 0 0 1 16 4v12a1.25 1.25 0 0 1-1.25 1.25h-9.5A1.25 1.25 0 0 1 4 16V4a1.25 1.25 0 0 1 1.25-1.25ZM7.25 6.75h5.5M7.25 10h5.5M7.25 13.25h3"
        )
    }
    val Add: ImageVector by lazy {
        lines(
            "M10 4v12M4 10h12"
        )
    }
    val Folder: ImageVector by lazy {
        lines(
            "M2.75 15.25v-10a1 1 0 0 1 1-1H7.5l1.75 2H15a1 1 0 0 1 1 1v1.5M2.75 15.25l2.1-5.7a1.2 1.2 0 0 1 1.15-.8h10.8a.8.8 0 0 1 .75 1.1l-1.75 4.9a1.2 1.2 0 0 1-1.15.8H3.2"
        )
    }
    val Star: ImageVector by lazy { lines(STAR) }
    val Lock: ImageVector by lazy {
        lines(
            "M5.5 9h9a1.25 1.25 0 0 1 1.25 1.25v5.5A1.25 1.25 0 0 1 14.5 17h-9a1.25 1.25 0 0 1-1.25-1.25v-5.5A1.25 1.25 0 0 1 5.5 9ZM6.75 9V6.25a3.25 3.25 0 0 1 6.5 0V9M10 12v2"
        )
    }
    val Trash: ImageVector by lazy {
        lines(
            "M3.5 5.5h13M8 5.5V4a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v1.5M5 5.5l.7 10a1.25 1.25 0 0 0 1.25 1.15h6.1a1.25 1.25 0 0 0 1.25-1.15l.7-10M8.25 8.75v4.75M11.75 8.75v4.75"
        )
    }
    val Back: ImageVector by lazy {
        lines(
            "M9 4.5 3.5 10 9 15.5M3.5 10h13"
        )
    }
    val Warning: ImageVector by lazy {
        lines(
            "M10 3.25 17.5 16.25h-15ZM10 8v4M10 14.1v.1"
        )
    }
    val Refresh: ImageVector by lazy {
        lines(
            "M16.5 9A6.7 6.7 0 0 0 4.5 6M4 3v3.5h3.5M3.5 11a6.7 6.7 0 0 0 12 3M16 17v-3.5h-3.5"
        )
    }
    val Close: ImageVector by lazy {
        lines(
            "M5.5 5.5l9 9M14.5 5.5l-9 9"
        )
    }
    val Ok: ImageVector by lazy {
        lines(
            "M6.7 10.2l2.3 2.3 4.4-4.8M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14Z"
        )
    }
    val StarFilled: ImageVector by lazy { lines(STAR, filled = STAR) }
    val Edit: ImageVector by lazy { lines("M3.5 16.5l.8-3.6L13.2 4a1.4 1.4 0 0 1 2 0l.8.8a1.4 1.4 0 0 1 0 2L7.1 15.7ZM11.7 5.5l2.8 2.8") }
    val Chat: ImageVector by lazy { lines("M4.5 4h11A1.5 1.5 0 0 1 17 5.5v7a1.5 1.5 0 0 1-1.5 1.5H9l-3.5 3V14h-1A1.5 1.5 0 0 1 3 12.5v-7A1.5 1.5 0 0 1 4.5 4ZM6.75 7.5h6.5M6.75 10.5h4") }
    val Down: ImageVector by lazy { lines("M5.5 8 10 12.5 14.5 8") }
    val More: ImageVector by lazy {
        val dot = "a1.35 1.35 0 1 0 0 2.7 1.35 1.35 0 0 0 0-2.7Z"
        lines("", filled = "M10 3.4${dot}M10 8.65${dot}M10 13.9${dot}")
    }

    private const val STAR = "M10.00 2.70L12.20 7.57L17.51 8.16L13.57 11.76L14.64 16.99L10.00 14.35L5.36 16.99L6.43 11.76L2.49 8.16L7.80 7.57Z"

    private fun lines(path: String, filled: String? = null): ImageVector {
        val black = SolidColor(Color.Black) // Icon() gives the color
        return ImageVector.Builder(
            defaultWidth = 20.dp, defaultHeight = 20.dp, viewportWidth = 20f, viewportHeight = 20f
        ).apply {
            if (path.isNotEmpty()) addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = black,
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
            if (filled != null) addPath(pathData = PathParser().parsePathString(filled).toNodes(), fill = black)
        }.build()
    }
}
