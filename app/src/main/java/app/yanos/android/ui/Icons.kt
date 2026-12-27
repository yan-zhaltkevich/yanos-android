package app.yanos.android.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The YanOS icons: the web app's 24×24 strokes (web/app.js, G), drawn as Compose vectors. */
object YIcons {
    val Home = icon("home", "M4 11l8-7 8 7v8a2 2 0 0 1-2 2h-3v-6h-6v6H6a2 2 0 0 1-2-2z")
    val Apps = icon("apps", rect(4f, 4f, 7f, 7f, 2.2f) + rect(13f, 4f, 7f, 7f, 2.2f) + rect(4f, 13f, 7f, 7f, 2.2f) + rect(13f, 13f, 7f, 7f, 3.5f))
    val Drive = icon("drive", "M3.5 8.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z")
    val Music = icon("music", "M9 18V6l11-2v12" + circle(6.5f, 18f, 2.5f) + circle(17.5f, 16f, 2.5f))
    val Gear = icon("gear", circle(12f, 12f, 3.2f) + "M12 2.8v2.6M12 18.6v2.6M4.2 7.5l2.2 1.3M17.6 15.2l2.2 1.3M4.2 16.5l2.2-1.3M17.6 8.8l2.2-1.3" + circle(12f, 12f, 7.2f))
    val Search = icon("search", circle(11f, 11f, 6.5f) + "M16 16l4.5 4.5")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Back = icon("back", "M15 5l-7 7 7 7")
    val Close = icon("close", "M6 6l12 12M18 6L6 18")
    val More = icon("more", fill = circle(5.5f, 12f, 1.3f) + circle(12f, 12f, 1.3f) + circle(18.5f, 12f, 1.3f))
    val Play = icon("play", "M8 5.5v13l11-6.5z", fill = "M8 5.5v13l11-6.5z", width = 1.5f)
    val Pause = icon("pause", "M8 5v14M16 5v14", width = 3f)
    val Previous = icon("prev", "M18 6l-8 6 8 6zM6 6v12", fill = "M18 6l-8 6 8 6z")
    val Next = icon("next", "M6 6l8 6-8 6zM18 6v12", fill = "M6 6l8 6-8 6z")
    val Shuffle = icon("shuffle", "M4 7h3l10 10h3M4 17h3l3-3M14 10l3-3h3M18 4l2 3-2 3M18 14l2 3-2 3")
    val Repeat = icon("repeat", "M4 11V9a3 3 0 0 1 3-3h12l-3-3M20 13v2a3 3 0 0 1-3 3H5l3 3")
    val Chevron = icon("chev", "M9 5l7 7-7 7")
    val Down = icon("down", "M6 9.5l6 6 6-6")
    val Lock = icon("lock", rect(5f, 10.5f, 14f, 9.5f, 2.5f) + "M8 10.5V8a4 4 0 0 1 8 0v2.5")
    val Telegram = icon("tg", "M21 4L3 11l6 2 2 6 3-4 5 4zM9 13l12-9")
    val GitHub = icon("github", "M9 19c-4 1.3-4-2-6-2.5M15 21v-3.4a3 3 0 0 0-.8-2.3c2.7-.3 5.5-1.3 5.5-6a4.7 4.7 0 0 0-1.3-3.2 4.3 4.3 0 0 0-.1-3.2s-1-.3-3.4 1.3a11.6 11.6 0 0 0-6 0C6.5 2.6 5.5 2.9 5.5 2.9a4.3 4.3 0 0 0-.1 3.2A4.7 4.7 0 0 0 4 9.3c0 4.6 2.8 5.7 5.5 6a3 3 0 0 0-.8 2.3V21")
    val Heart = icon("heart", "M12 20s-7-4.4-8.6-8.8C2.3 8.1 4.3 5 7.4 5c1.8 0 3.3 1 4.6 2.7C13.3 6 14.8 5 16.6 5c3.1 0 5.1 3.1 4 6.2C19 15.6 12 20 12 20z")
    val Globe = icon("globe", circle(12f, 12f, 9f) + "M3 12h18M12 3c2.6 2.7 4 5.7 4 9s-1.4 6.3-4 9c-2.6-2.7-4-5.7-4-9s1.4-6.3 4-9z")
    val Upload = icon("upload", "M12 16V4M7 9l5-5 5 5M5 20h14")
    val Download = icon("download", "M12 4v12M7 11l5 5 5-5M5 20h14")
    val File = icon("file", "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM14 3v5h5")
    val Image = icon("img", rect(3.5f, 4.5f, 17f, 15f, 3f) + circle(9f, 10f, 1.7f) + "M20.5 16l-5-5-8 8.5")
    val Film = icon("film", rect(3.5f, 5f, 17f, 14f, 3f) + "M3.5 9h17M3.5 15h17M8 5v14M16 5v14")
    val Wave = icon("wave", "M3 12h2l2-5 3 10 3-14 3 12 2-3h3")
    val Doc = icon("doc", "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM9 12h6M9 15.5h6M9 8.5h2")
    val Sheet = icon("sheet", rect(3.5f, 4f, 17f, 16f, 3f) + "M3.5 9.5h17M3.5 14.5h17M9.5 4v16")
    val Pdf = icon("pdf", "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM8.5 16.5c1.5-3 3.5-7 4-8 .5 2 2 4 3 5-2-.3-5 .5-7 3z")
    val Zip = icon("zip", "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM11 3v2h2v2h-2v2h2v2h-2v3")
    val Code = icon("code", "M8 8l-4 4 4 4M16 8l4 4-4 4M13.5 5l-3 14")
    val Shield = icon("shield", "M12 3l7 3v5c0 4.5-3 8.5-7 10-4-1.5-7-5.5-7-10V6zM9 12l2 2 4-4")
    val People = icon("people", circle(9f, 8.5f, 3f) + "M3.5 19c.6-3.3 2.8-5 5.5-5s4.9 1.7 5.5 5" + circle(16.5f, 9.5f, 2.4f) + "M15.5 14.2c2.3 0 4.4 1.4 5 4.3")
    val Trash = icon("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2")
    val Edit = icon("edit", "M4 20l4-1 11-11-3-3L5 16zM14 6l3 3")
    val FolderPlus = icon("folderplus", "M3.5 8.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2zM12 11v5M9.5 13.5h5")
    val Move = icon("move", "M3.5 8.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2zM10 14h5M13 11.5l2.5 2.5-2.5 2.5")
    val Info = icon("info", circle(12f, 12f, 9f) + "M12 11v5M12 8v.01")
    val SignOut = icon("logout", "M10 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h4M15 8l4 4-4 4M19 12H9")
    val Ban = icon("ban", circle(12f, 12f, 8.5f) + "M6 6l12 12")
    val Eye = icon("eye", "M2.5 12S6 5 12 5s9.5 7 9.5 7-3.5 7-9.5 7-9.5-7-9.5-7z" + circle(12f, 12f, 3f))
    val EyeOff = icon("eyeoff", "M3 3l18 18M10.6 5.1A9.7 9.7 0 0 1 12 5c6 0 9.5 7 9.5 7a16 16 0 0 1-3 3.8M6.3 6.4A16 16 0 0 0 2.5 12S6 19 12 19a9 9 0 0 0 4.6-1.2M9.9 9.9a3 3 0 0 0 4.2 4.2")
    val Phone = icon("phone", rect(6.5f, 2.5f, 11f, 19f, 3f) + "M11 18.5h2")
    val Box = icon("box", "M4 8l8-4 8 4v8l-8 4-8-4zM4 8l8 4 8-4M12 12v8")
    val Star = icon("star", "M12 3.5l2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8-4.2-4.1 5.8-.8z")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5")
    val Cloud = icon("cloud", "M7 18a4.5 4.5 0 0 1-.6-9 6 6 0 0 1 11.4 1.6A3.8 3.8 0 0 1 17.5 18z")
    val External = icon("ext", "M14 4h6v6M20 4l-9 9M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4")
    val Expand = icon("expand", "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Shrink = icon("shrink", "M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    val Refresh = icon("refresh", "M19.5 10A8 8 0 0 0 5.2 7.2L4 8.5M4 4v4.5h4.5M4.5 14a8 8 0 0 0 14.3 2.8l1.2-1.3M20 20v-4.5h-4.5")
    val Sparkle = icon("sparkle", "M12 3.5l1.9 5.1 5.1 1.9-5.1 1.9L12 17.5l-1.9-5.1L5 10.5l5.1-1.9zM18.5 15.5l.7 1.8 1.8.7-1.8.7-.7 1.8-.7-1.8-1.8-.7 1.8-.7z")
    val Bookmark = icon("bookmark", "M7 3.5h10a1 1 0 0 1 1 1V20l-6-4-6 4V4.5a1 1 0 0 1 1-1z")
    val Logo = icon("logo", "M6 4.5l6 7 6-7M12 11.5v8", width = 2.6f)

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r},${y}h${w - 2 * r}a$r,$r 0 0 1 $r,${r}v${h - 2 * r}a$r,$r 0 0 1 ${-r},${r}h${-(w - 2 * r)}a$r,$r 0 0 1 ${-r},${-r}v${-(h - 2 * r)}a$r,$r 0 0 1 $r,${-r}z"

    private fun icon(name: String, stroke: String? = null, fill: String? = null, width: Float = 2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        if (fill != null) b.addPath(addPathNodes(fill), fill = SolidColor(Color.Black))
        if (stroke != null) {
            b.addPath(
                addPathNodes(stroke),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }
}

/** The web app's icon gradients (GR in web/app.js), by name. */
object Gradients {
    private val all = mapOf(
        "blue" to (0xFF3C7BFF to 0xFF6A4DFF), "violet" to (0xFF8B5CF6 to 0xFFC04CFF), "pink" to (0xFFFF4D8D to 0xFFFF8A5C),
        "orange" to (0xFFFF8A3D to 0xFFFFB020), "green" to (0xFF12B886 to 0xFF5FD068), "teal" to (0xFF14B8C4 to 0xFF3C7BFF),
        "red" to (0xFFFF4D4F to 0xFFFF8A3D), "indigo" to (0xFF4C6EF5 to 0xFF15AABF), "slate" to (0xFF5C677D to 0xFF2F3A52),
        "gold" to (0xFFF2B705 to 0xFFFF7A00), "lime" to (0xFF7AC143 to 0xFF20C997), "night" to (0xFF2A2F6B to 0xFF7B5CFF),
        "tg" to (0xFF2AABEE to 0xFF3768FF),
    )
    val names = all.keys.filter { it != "tg" }
    fun of(name: String?): androidx.compose.ui.graphics.Brush {
        val (a, b) = all[name] ?: all.getValue("blue")
        return androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(a), Color(b)))
    }
}
