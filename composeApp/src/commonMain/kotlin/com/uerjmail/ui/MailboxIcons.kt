package com.uerjmail.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.path
import com.uerjmail.domain.model.MailFolder

internal fun mailFolderIcon(folder: MailFolder): androidx.compose.ui.graphics.vector.ImageVector =
    mailboxIcon("MailFolder_${folder.name}")

internal fun mailboxActionIcon(action: String): androidx.compose.ui.graphics.vector.ImageVector =
    mailboxIcon("Mailbox_$action")

private fun mailboxIcon(name: String): androidx.compose.ui.graphics.vector.ImageVector {
    return androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        this.path(
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            when (name) {
                "MailFolder_Inbox" -> {
                    moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
                    moveTo(3f, 12f); lineTo(8f, 12f); lineTo(10f, 15f); lineTo(14f, 15f); lineTo(16f, 12f); lineTo(21f, 12f)
                }
                "MailFolder_Drafts" -> {
                    moveTo(14f, 2f); lineTo(6f, 2f); curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
                    lineTo(4f, 20f); curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); lineTo(18f, 22f)
                    curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 8f); close()
                    moveTo(14f, 2f); lineTo(14f, 8f); lineTo(20f, 8f)
                    moveTo(8f, 13f); lineTo(16f, 13f); moveTo(8f, 17f); lineTo(14f, 17f)
                }
                "MailFolder_Sent" -> {
                    moveTo(22f, 2f); lineTo(11f, 13f); moveTo(22f, 2f); lineTo(15f, 22f)
                    lineTo(11f, 13f); lineTo(2f, 9f); close()
                }
                "MailFolder_Trash" -> {
                    moveTo(3f, 6f); lineTo(21f, 6f); moveTo(8f, 6f); lineTo(8f, 4f); lineTo(16f, 4f); lineTo(16f, 6f)
                    moveTo(19f, 6f); lineTo(18f, 20f); lineTo(6f, 20f); lineTo(5f, 6f)
                    moveTo(10f, 11f); lineTo(10f, 16f); moveTo(14f, 11f); lineTo(14f, 16f)
                }
                "MailFolder_Junk" -> {
                    moveTo(12f, 22f); curveTo(12f, 22f, 20f, 18f, 20f, 11f); lineTo(20f, 5f); lineTo(12f, 2f)
                    lineTo(4f, 5f); lineTo(4f, 11f); curveTo(4f, 18f, 12f, 22f, 12f, 22f); close()
                    moveTo(12f, 8f); lineTo(12f, 12f); moveTo(12f, 16f); lineTo(12.01f, 16f)
                }
                "Mailbox_menu" -> {
                    moveTo(3f, 6f); lineTo(21f, 6f); moveTo(3f, 12f); lineTo(21f, 12f); moveTo(3f, 18f); lineTo(21f, 18f)
                }
                "Mailbox_refresh" -> {
                    moveTo(20f, 11f); curveTo(19.5f, 6.5f, 14.8f, 3f, 10.2f, 4.2f); curveTo(7.8f, 4.8f, 6f, 6.2f, 5f, 8f)
                    moveTo(4f, 4f); lineTo(4f, 8f); lineTo(8f, 8f)
                    moveTo(4f, 13f); curveTo(4.5f, 17.5f, 9.2f, 21f, 13.8f, 19.8f); curveTo(16.2f, 19.2f, 18f, 17.8f, 19f, 16f)
                    moveTo(20f, 20f); lineTo(20f, 16f); lineTo(16f, 16f)
                }
                "Mailbox_back" -> {
                    moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
                }
                "Mailbox_compose" -> {
                    moveTo(12f, 20f); lineTo(5f, 20f); curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                    lineTo(3f, 6f); curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); lineTo(15f, 4f)
                    moveTo(14f, 18f); lineTo(20.5f, 11.5f); curveTo(21.3f, 10.7f, 21.3f, 9.4f, 20.5f, 8.6f)
                    curveTo(19.7f, 7.8f, 18.4f, 7.8f, 17.6f, 8.6f); lineTo(11f, 15f); lineTo(10f, 19f); close()
                }
                "Mailbox_theme_system" -> {
                    moveTo(12f, 3f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 21f)
                    moveTo(3f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(21f, 12f)
                    moveTo(5.6f, 5.6f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(18.4f, 18.4f)
                    moveTo(18.4f, 5.6f); lineTo(17f, 7f); moveTo(7f, 17f); lineTo(5.6f, 18.4f)
                    moveTo(16f, 12f); curveTo(16f, 14.2f, 14.2f, 16f, 12f, 16f)
                    curveTo(9.8f, 16f, 8f, 14.2f, 8f, 12f); curveTo(8f, 9.8f, 9.8f, 8f, 12f, 8f)
                    curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
                }
                "Mailbox_theme_light" -> {
                    moveTo(16f, 12f); curveTo(16f, 14.2f, 14.2f, 16f, 12f, 16f)
                    curveTo(9.8f, 16f, 8f, 14.2f, 8f, 12f); curveTo(8f, 9.8f, 9.8f, 8f, 12f, 8f)
                    curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
                    moveTo(12f, 2f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 22f)
                    moveTo(2f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(22f, 12f)
                    moveTo(4.9f, 4.9f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(19.1f, 19.1f)
                    moveTo(19.1f, 4.9f); lineTo(17f, 7f); moveTo(7f, 17f); lineTo(4.9f, 19.1f)
                }
                "Mailbox_theme_dark" -> {
                    moveTo(20f, 15.2f); curveTo(18.4f, 16.3f, 16.5f, 17f, 14.4f, 17f)
                    curveTo(9.2f, 17f, 5f, 12.8f, 5f, 7.6f); curveTo(5f, 5.5f, 5.7f, 3.6f, 6.8f, 2f)
                    curveTo(2.8f, 4f, 1f, 8.3f, 2.2f, 12.5f); curveTo(3.6f, 17.6f, 8.9f, 20.8f, 14f, 19.4f)
                    curveTo(16.7f, 18.7f, 18.8f, 17.1f, 20f, 15.2f)
                }
                else -> {
                    moveTo(21f, 8f); lineTo(21f, 21f); lineTo(3f, 21f); lineTo(3f, 3f); lineTo(15f, 3f); close()
                    moveTo(13f, 3f); lineTo(13f, 9f); lineTo(21f, 9f)
                    moveTo(8f, 13f); lineTo(16f, 13f); moveTo(8f, 17f); lineTo(14f, 17f)
                }
            }
        }
    }.build()
}
