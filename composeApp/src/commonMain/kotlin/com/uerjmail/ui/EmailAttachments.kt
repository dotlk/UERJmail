
package com.uerjmail.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart
import kotlinx.coroutines.launch

@Composable
fun EmailAttachments(
    attachments: List<EmailPart>,
    email: String,
    mailService: SOGoMailService,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty()) return

    val scope = rememberCoroutineScope()
    val attachmentOpener = rememberAttachmentOpener()

    var downloadingFilename by remember {
        mutableStateOf<String?>(null)
    }

    var pendingAttachment by remember {
        mutableStateOf<EmailPart?>(null)
    }

    var downloadError by remember {
        mutableStateOf<String?>(null)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider()

        Text(
            text = "Anexos (${attachments.size})",
            style = MaterialTheme.typography.titleMedium
        )

        attachments.forEach { attachment ->
            val filename = attachment.filename ?: "Arquivo sem nome"
            val isDownloading = downloadingFilename == filename

            val contentType = attachment.contentType
                ?.substringBefore(";")
                ?.trim()
                ?.lowercase()
                .orEmpty()

            val extension = filename
                .substringAfterLast('.', "")
                .lowercase()

            val icon = when {
                contentType.startsWith("image/") ||
                    extension in setOf(
                        "png", "jpg", "jpeg", "gif",
                        "webp", "bmp", "svg"
                    ) -> AttachmentIcons.Image

                contentType == "application/pdf" ||
                    extension == "pdf" -> AttachmentIcons.Pdf

                contentType.startsWith("text/") ||
                    extension in setOf(
                        "txt", "md", "csv", "log"
                    ) -> AttachmentIcons.Document

                else -> AttachmentIcons.Paperclip
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        enabled = downloadingFilename == null &&
                            !attachment.downloadUrl.isNullOrBlank()
                    ) {
                        pendingAttachment = attachment
                    },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(4.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = filename,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    val details = listOfNotNull(
                        attachment.contentType,
                        attachment.size
                            ?.takeIf { it.isNotBlank() }
                            ?.let { "$it bytes" }
                    ).joinToString(" \u00B7 ")

                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isDownloading) {
                        Text(
                            text = "Baixando...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (contentType.startsWith("image/")) {
                    AttachmentImagePreview(
                        attachment = attachment,
                        mailService = mailService
                    )
                }
                }
            }
        }

        pendingAttachment?.let { attachmentToDownload ->
            val filename = attachmentToDownload.filename ?: "Arquivo sem nome"
            AlertDialog(
                onDismissRequest = { pendingAttachment = null },
                title = { Text("Baixar anexo?") },
                text = {
                    Text(
                        "Deseja baixar \"$filename\"?"
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingAttachment = null
                            scope.launch {
                                downloadingFilename = filename
                                downloadError = null
                                try {
                                    val result = attachmentOpener(
                                        attachmentToDownload,
                                        mailService,
                                        null
                                    )
                                    result.exceptionOrNull()?.let { exception ->
                                        downloadError = exception.message
                                            ?: "Falha ao baixar anexo."
                                    }
                                } catch (exception: Exception) {
                                    downloadError = exception.message
                                        ?: "Falha ao baixar anexo."
                                } finally {
                                    downloadingFilename = null
                                }
                            }
                        }
                    ) {
                        Text("Baixar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingAttachment = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        downloadError?.let { error ->
            AlertDialog(
                onDismissRequest = { downloadError = null },
                title = { Text("Não foi possível concluir") },
                text = { Text(error) },
                confirmButton = {
                    TextButton(onClick = { downloadError = null }) {
                        Text("OK")
                    }
                }
            )
        }

        HorizontalDivider()
    }
}
