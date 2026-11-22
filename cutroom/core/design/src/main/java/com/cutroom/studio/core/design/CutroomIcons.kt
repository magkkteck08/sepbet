package com.cutroom.studio.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object CutroomIcons {
    private fun icon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = draw
            )
        }.build()

    val Home: ImageVector by lazy { icon("Home") { moveTo(3f, 10.5f); lineTo(12f, 3f); lineTo(21f, 10.5f); moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f) } }
    val Record: ImageVector by lazy { icon("Record") { moveTo(12f, 4f); lineTo(17.7f, 6.3f); lineTo(20f, 12f); lineTo(17.7f, 17.7f); lineTo(12f, 20f); lineTo(6.3f, 17.7f); lineTo(4f, 12f); lineTo(6.3f, 6.3f); close(); moveTo(12f, 9.5f); lineTo(14.5f, 12f); lineTo(12f, 14.5f); lineTo(9.5f, 12f); close() } }
    val Studio: ImageVector by lazy { icon("Studio") { moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close(); moveTo(3f, 10f); lineTo(21f, 10f); moveTo(8f, 5f); lineTo(10f, 10f); moveTo(14f, 5f); lineTo(16f, 10f) } }
    val Projects: ImageVector by lazy { icon("Projects") { moveTo(3f, 6f); lineTo(9.5f, 6f); lineTo(11.5f, 8.5f); lineTo(21f, 8.5f); lineTo(21f, 19f); lineTo(3f, 19f); close() } }
    val Settings: ImageVector by lazy { icon("Settings") { moveTo(4f, 7f); lineTo(20f, 7f); moveTo(4f, 12f); lineTo(20f, 12f); moveTo(4f, 17f); lineTo(20f, 17f); moveTo(9f, 5f); lineTo(9f, 9f); moveTo(15f, 10f); lineTo(15f, 14f); moveTo(11f, 15f); lineTo(11f, 19f) } }
    val Plus: ImageVector by lazy { icon("Plus") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) } }
    val Screen: ImageVector by lazy { icon("Screen") { moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 16f); lineTo(3f, 16f); close(); moveTo(8f, 20f); lineTo(16f, 20f); moveTo(12f, 16f); lineTo(12f, 20f) } }
    val Camera: ImageVector by lazy { icon("Camera") { moveTo(3f, 7f); lineTo(15f, 7f); lineTo(15f, 17f); lineTo(3f, 17f); close(); moveTo(15f, 10.5f); lineTo(21f, 7.5f); lineTo(21f, 16.5f); lineTo(15f, 13.5f) } }
    val ImportMedia: ImageVector by lazy { icon("ImportMedia") { moveTo(12f, 4f); lineTo(12f, 15f); moveTo(8f, 11f); lineTo(12f, 15f); lineTo(16f, 11f); moveTo(4f, 19f); lineTo(20f, 19f) } }
    val Back: ImageVector by lazy { icon("Back") { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) } }
    val Undo: ImageVector by lazy { icon("Undo") { moveTo(9f, 7f); lineTo(4f, 11f); lineTo(9f, 15f); moveTo(4f, 11f); lineTo(15f, 11f); lineTo(19f, 13.5f); lineTo(19f, 17f) } }
    val Redo: ImageVector by lazy { icon("Redo") { moveTo(15f, 7f); lineTo(20f, 11f); lineTo(15f, 15f); moveTo(20f, 11f); lineTo(9f, 11f); lineTo(5f, 13.5f); lineTo(5f, 17f) } }
    val Play: ImageVector by lazy { icon("Play") { moveTo(8f, 5.5f); lineTo(18.5f, 12f); lineTo(8f, 18.5f); close() } }
    val Pause: ImageVector by lazy { icon("Pause") { moveTo(8f, 5.5f); lineTo(8f, 18.5f); moveTo(16f, 5.5f); lineTo(16f, 18.5f) } }
    val Trim: ImageVector by lazy { icon("Trim") { moveTo(5f, 5f); lineTo(5f, 19f); moveTo(19f, 5f); lineTo(19f, 19f); moveTo(5f, 8f); lineTo(19f, 8f); moveTo(5f, 16f); lineTo(19f, 16f) } }
    val Split: ImageVector by lazy { icon("Split") { moveTo(12f, 3f); lineTo(12f, 21f); moveTo(4f, 8f); lineTo(8.5f, 8f); lineTo(8.5f, 16f); lineTo(4f, 16f); moveTo(20f, 8f); lineTo(15.5f, 8f); lineTo(15.5f, 16f); lineTo(20f, 16f) } }
    val Audio: ImageVector by lazy { icon("Audio") { moveTo(5f, 10f); lineTo(5f, 14f); moveTo(9f, 7f); lineTo(9f, 17f); moveTo(13f, 4.5f); lineTo(13f, 19.5f); moveTo(17f, 8f); lineTo(17f, 16f); moveTo(20f, 10.5f); lineTo(20f, 13.5f) } }
    val Text: ImageVector by lazy { icon("Text") { moveTo(5f, 6f); lineTo(19f, 6f); moveTo(12f, 6f); lineTo(12f, 19f); moveTo(9f, 19f); lineTo(15f, 19f) } }
    val Image: ImageVector by lazy { icon("Image") { moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close(); moveTo(4f, 15.5f); lineTo(9.5f, 10.5f); lineTo(14f, 15f); lineTo(16.5f, 12.5f); lineTo(20f, 16f) } }
    val Colour: ImageVector by lazy { icon("Colour") { moveTo(12f, 4f); lineTo(18f, 13.5f); lineTo(16f, 18.5f); lineTo(12f, 20f); lineTo(8f, 18.5f); lineTo(6f, 13.5f); close() } }
    val Transitions: ImageVector by lazy { icon("Transitions") { moveTo(4f, 6f); lineTo(11f, 6f); lineTo(11f, 18f); lineTo(4f, 18f); close(); moveTo(13f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(13f, 18f); close(); moveTo(9.5f, 12f); lineTo(14.5f, 12f) } }
    val Effects: ImageVector by lazy { icon("Effects") { moveTo(12f, 3.5f); lineTo(14f, 9.5f); lineTo(20f, 11.5f); lineTo(14f, 13.5f); lineTo(12f, 19.5f); lineTo(10f, 13.5f); lineTo(4f, 11.5f); lineTo(10f, 9.5f); close() } }
}
