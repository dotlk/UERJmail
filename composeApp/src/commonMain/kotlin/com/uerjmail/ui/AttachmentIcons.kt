
package com.uerjmail.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path

object AttachmentIcons {

    private val iconStroke = SolidColor(Color.Black)

    val Paperclip: ImageVector by lazy {
        ImageVector.Builder(
            name = "Paperclip",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = iconStroke,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21.44f, 11.05f)
                lineTo(12.25f, 20.24f)
                curveTo(9.91f, 22.58f, 6.12f, 22.58f, 3.78f, 20.24f)
                curveTo(1.44f, 17.9f, 1.44f, 14.11f, 3.78f, 11.77f)
                lineTo(13.67f, 1.88f)
                curveTo(15.23f, 0.32f, 17.76f, 0.32f, 19.32f, 1.88f)
                curveTo(20.88f, 3.44f, 20.88f, 5.97f, 19.32f, 7.53f)
                lineTo(9.42f, 17.43f)
                curveTo(8.64f, 18.21f, 7.38f, 18.21f, 6.6f, 17.43f)
                curveTo(5.82f, 16.65f, 5.82f, 15.39f, 6.6f, 14.61f)
                lineTo(15.79f, 5.42f)
            }
        }.build()
    }

    val Image: ImageVector by lazy {
        ImageVector.Builder(
            name = "Image",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = iconStroke,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 3f)
                lineTo(21f, 3f)
                lineTo(21f, 21f)
                lineTo(3f, 21f)
                close()

                moveTo(3f, 16f)
                lineTo(8f, 11f)
                lineTo(12f, 15f)
                lineTo(15f, 12f)
                lineTo(21f, 18f)

                moveTo(18f, 8f)
                curveTo(18f, 8.83f, 17.33f, 9.5f, 16.5f, 9.5f)
                curveTo(15.67f, 9.5f, 15f, 8.83f, 15f, 8f)
                curveTo(15f, 7.17f, 15.67f, 6.5f, 16.5f, 6.5f)
                curveTo(17.33f, 6.5f, 18f, 7.17f, 18f, 8f)
                close()
            }
        }.build()
    }

    val Pdf: ImageVector by lazy {
        ImageVector.Builder(
            name = "Pdf",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = iconStroke,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 2f)
                lineTo(6f, 2f)
                curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                lineTo(18f, 22f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                lineTo(20f, 9f)
                close()

                moveTo(13f, 2f)
                lineTo(13f, 9f)
                lineTo(20f, 9f)

                moveTo(7f, 14f)
                lineTo(9f, 14f)
                curveTo(10.5f, 14f, 10.5f, 17f, 9f, 17f)
                lineTo(7f, 17f)
                close()

                moveTo(12f, 17f)
                lineTo(12f, 14f)
                lineTo(14f, 14f)
                curveTo(17f, 14f, 17f, 17f, 14f, 17f)
                close()

                moveTo(19f, 14f)
                lineTo(17f, 14f)
                lineTo(17f, 17f)
                moveTo(17f, 15.5f)
                lineTo(18.5f, 15.5f)
            }
        }.build()
    }

    val Document: ImageVector by lazy {
        ImageVector.Builder(
            name = "Document",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = iconStroke,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 2f)
                lineTo(6f, 2f)
                curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                lineTo(18f, 22f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                lineTo(20f, 9f)
                close()

                moveTo(13f, 2f)
                lineTo(13f, 9f)
                lineTo(20f, 9f)

                moveTo(8f, 13f)
                lineTo(16f, 13f)

                moveTo(8f, 17f)
                lineTo(16f, 17f)
            }
        }.build()
    }

    val Back: ImageVector by lazy {
        ImageVector.Builder(
            name = "Back",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 6f)
                lineTo(9f, 12f)
                lineTo(15f, 18f)
            }
        }.build()
    }
}
