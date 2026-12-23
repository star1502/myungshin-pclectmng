package com.example.pclectmng.occupy.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lucide 아이콘(ISC 라이선스). 디자인 시스템 규칙대로 24 격자, 선 굵기 2.25, 둥근 끝.
 * 경로는 화면 설계에 들어 있는 SVG를 그대로 옮겼다. 색은 그릴 때 tint로 정한다.
 */
object Lucide {
    val chevronDown = icon("chevron-down", "m6 9 6 6 6-6")
    val chevronLeft = icon("chevron-left", "m15 18-6-6 6-6")
    val chevronRight = icon("chevron-right", "m9 18 6-6-6-6")
    val chevronsLeft = icon("chevrons-left", "m11 17-5-5 5-5", "m18 17-5-5 5-5")
    val chevronsRight = icon("chevrons-right", "m6 17 5-5-5-5", "m13 17 5-5-5-5")
    val chevronsUpDown = icon("chevrons-up-down", "m7 15 5 5 5-5", "m7 9 5-5 5 5")
    val calendarDays = icon(
        "calendar-days",
        "M8 2v4", "M16 2v4", rect(3, 4, 18, 18, 2), "M3 10h18",
        "M8 14h.01", "M12 14h.01", "M16 14h.01", "M8 18h.01", "M12 18h.01", "M16 18h.01",
    )
    val panelLeftClose = icon("panel-left-close", rect(3, 3, 18, 18, 2), "M9 3v18", "m16 15-3-3 3-3")
    val panelLeftOpen = icon("panel-left-open", rect(3, 3, 18, 18, 2), "M9 3v18", "m14 9 3 3-3 3")
    val eyeOff = icon(
        "eye-off",
        "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
        "M14.084 14.158a3 3 0 0 1-4.242-4.242",
        "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
        "m2 2 20 20",
    )
    val table = icon("table", "M12 3v18", rect(3, 3, 18, 18, 2), "M3 9h18", "M3 15h18")
    val list = icon("list", "M3 12h.01", "M3 18h.01", "M3 6h.01", "M8 12h13", "M8 18h13", "M8 6h13")
    val triangleAlert = icon(
        "triangle-alert",
        "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3", "M12 9v4", "M12 17h.01",
    )
    val building = icon(
        "building-2",
        "M6 22V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v18Z", "M6 12H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h2",
        "M18 9h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2", "M10 6h4", "M10 10h4", "M10 14h4", "M10 18h4",
    )
    val monitor = icon("monitor", rect(2, 3, 20, 14, 2), "M8 21h8", "M12 17v4")
    val calendarX = icon("calendar-x", "M8 2v4", "M16 2v4", rect(3, 4, 18, 18, 2), "M3 10h18", "m14 14-4 4", "m10 14 4 4")
    val calendarRange = icon(
        "calendar-range",
        rect(3, 4, 18, 18, 2), "M16 2v4", "M3 10h18", "M8 2v4", "M17 14h-6", "M13 18H7", "M7 14h.01", "M17 18h.01",
    )
    val info = icon("info", circle(12, 12, 10), "M12 16v-4", "M12 8h.01")
    val circleAlert = icon("circle-alert", circle(12, 12, 10), "M12 8v4", "M12 16h.01")
    val circleCheck = icon("circle-check", circle(12, 12, 10), "m9 12 2 2 4-4")
    val plus = icon("plus", "M5 12h14", "M12 5v14")
    val ellipsis = icon("ellipsis", circle(12, 12, 1), circle(19, 12, 1), circle(5, 12, 1))
    val copy = icon("copy", rect(8, 8, 14, 14, 2), "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2")
    val history = icon("history", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2")
    val check = icon("check", "M20 6 9 17l-5-5")
    val circle = icon("circle", circle(12, 12, 9))
    val lock = icon("lock", rect(3, 11, 18, 11, 2), "M7 11V7a5 5 0 0 1 10 0v4")
    val download = icon("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3")
    val search = icon("search", circle(11, 11, 8), "m21 21-4.3-4.3")
    val arrowDown = icon("arrow-down", "M12 5v14", "m19 12-7 7-7-7")
    val terminal = icon("terminal", "m4 17 6-6-6-6", "M12 19h8")
    val x = icon("x", "M18 6 6 18", "m6 6 12 12")
    val menu = icon("menu", "M4 12h16", "M4 6h16", "M4 18h16")
    val settings = icon(
        "settings",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        circle(12, 12, 3),
    )
    val folderOpen = icon(
        "folder-open",
        "m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2",
    )

    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 16.dp, 16.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2.25f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun circle(cx: Int, cy: Int, r: Int) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun rect(x: Int, y: Int, w: Int, h: Int, r: Int) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}" +
            "a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"
}
