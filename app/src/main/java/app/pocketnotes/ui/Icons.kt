package app.pocketnotes.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons from the design, drawn on a 24 by 24 grid. */
object Icons {
    val Search = icon("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M16.5 16.5L21 21")
    val Back = icon("M20 12H4M11 5l-7 7l7 7")
    val Close = icon("M6 6l12 12M18 6L6 18")
    val OpenElsewhere = icon("M10 5H5v14h14v-5M14 4h6v6M20 4l-9 9")
    val Delete = icon("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val Edit = icon("M4 20l1-5L16 4l4 4L9 19zM13 7l4 4")
    val Check = icon("M5 13l5 5L19 7", 3.2f)
    val Add = icon("M12 5v14M5 12h14", 2f)
    val Links = icon("M4 5h16v5H4zM4 14h16v5H4z")
    val Collection = icon("M4 8h16v12H4zM6.5 4.5h11")
    val Suggestions = icon("M12 3.5l2.2 6.3l6.3 2.2l-6.3 2.2L12 20.5l-2.2-6.3L3.5 12l6.3-2.2z")
    val Cutlery = icon("M7 3v7a3 3 0 0 0 6 0V3M10 3v18M18 21V3c-3 2-3 8 0 10")
    val Headphones = icon("M4 15v-3a8 8 0 0 1 16 0v3M4 14h3v6H4zM17 14h3v6h-3z")
    val Book = icon("M12 6c-3-2-6-2-9-1v14c3-1 6-1 9 1c3-2 6-2 9-1V5c-3-1-6-1-9 1zM12 6v14")
    val Play = icon("M7 4l13 8l-13 8z")
    val Settings = icon("M10.4 5.2L10.6 2.5L13.4 2.5L13.6 5.2L15.7 6.0L17.7 4.3L19.7 6.3L18.0 8.3L18.8 10.4L21.5 10.6L21.5 13.4L18.8 13.6L18.0 15.7L19.7 17.7L17.7 19.7L15.7 18.0L13.6 18.8L13.4 21.5L10.6 21.5L10.4 18.8L8.3 18.0L6.3 19.7L4.3 17.7L6.0 15.7L5.2 13.6L2.5 13.4L2.5 10.6L5.2 10.4L6.0 8.3L4.3 6.3L6.3 4.3L8.3 6.0zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6", 1.7f)
    val Bell = icon("M6 17V11a6 6 0 0 1 12 0v6l1.5 1.5h-15zM10 21.5h4")
    val Offline = icon("M12 4v11M7.5 10.5L12 15l4.5-4.5M5 20h14")
    val Image = icon("M4 5h16v14H4zM4 16l5-5l4 4l2.5-2.5L20 17M15.5 9h.01")
    val Backup = icon("M7 18.5a4.5 4.5 0 0 1-.6-9a6 6 0 0 1 11.5 1.2a4 4 0 0 1-.4 7.8M12 20v-8M9 14.5l3-3l3 3")
    val Phone = icon("M7 3h10v18H7zM11 18h2")
    val Link = icon("M11 8H8a4 4 0 0 0 0 8h3M13 8h3a4 4 0 0 1 0 8h-3M9 12h6")

    private fun icon(path: String, strokeWidth: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}
