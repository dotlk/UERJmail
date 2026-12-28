package com.uerjmail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart
import com.uerjmail.ui.HtmlEmailViewer

/** A presentation-only message view. The caller owns loading and message data. */
@Composable
fun EmailMessageScreen(
    subject: String,
    senderName: String,
    senderAddress: String,
    recipients: List<String>,
    date: String,
    bodyContent: String?,
    bodyContentType: String?,
    renderedHtml: String?,
    emailResourceBaseUrl: String?,
    darkTheme: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    isRead: Boolean,
    isMarkingRead: Boolean,
    markReadErrorMessage: String?,
    onMarkRead: () -> Unit,
    isFavorite: Boolean,
    isFavoriteLoading: Boolean,
    favoriteErrorMessage: String?,
    onToggleFavorite: () -> Unit,
    isInTrash: Boolean,
    isDeleteLoading: Boolean,
    deleteErrorMessage: String?,
    onDeleteMessage: () -> Unit,
    isDraft: Boolean,
    draftEditErrorMessage: String?,
    onEditDraft: () -> Unit,
    onReply: () -> Unit,
    attachments: List<EmailPart>,
    email: String,
    mailService: SOGoMailService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showReplyFab = !isDraft && !isLoading && errorMessage == null
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = if (showReplyFab) 104.dp else 28.dp)
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = emailBackIcon(),
                    contentDescription = "Voltar para a caixa de mensagens"
                )
            }
            Text(
                text = "Mensagem",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Text(
            text = subject.ifBlank { "(Sem assunto)" },
            modifier = Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(20.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (senderName.ifBlank { senderAddress }
                                    .trim().firstOrNull()?.uppercase() ?: "?"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = senderName.ifBlank { senderAddress.ifBlank { "Remetente desconhecido" } },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (senderAddress.isNotBlank() && senderAddress != senderName) {
                            Text(
                                text = senderAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FavoriteButton(
                        isFavorite = isFavorite,
                        isLoading = isFavoriteLoading,
                        onClick = onToggleFavorite
                    )
                    if (isDraft) {
                        IconButton(
                            onClick = onEditDraft,
                            enabled = !isLoading
                        ) {
                            Icon(
                                imageVector = emailEditIcon(),
                                contentDescription = "Editar rascunho",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    DeleteMessageButton(
                        isInTrash = isInTrash,
                        isLoading = isDeleteLoading,
                        onConfirmDelete = onDeleteMessage
                    )
                }

                favoriteErrorMessage?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                deleteErrorMessage?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                draftEditErrorMessage?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (!isRead) {
                    TextButton(
                        onClick = onMarkRead,
                        enabled = !isMarkingRead
                    ) {
                        if (isMarkingRead) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Marcar como lida")
                        }
                    }
                }
                markReadErrorMessage?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (recipients.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Para",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = recipients.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (date.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        when {
            isLoading -> MessageState {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Carregando mensagem\u2026")
            }

            errorMessage != null -> Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = errorMessage,
                    modifier = Modifier.padding(18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }

            else -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    when {
                        bodyContent == null -> Text(
                            text = "N\u00E3o foi poss\u00EDvel identificar o corpo da mensagem.",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        bodyContentType?.startsWith("text/html", ignoreCase = true) == true -> {
                            if (renderedHtml != null) {
                                HtmlEmailViewer(
                                    html = renderedHtml,
                                    darkTheme = darkTheme,
                                    relativeResourceBaseUrl = emailResourceBaseUrl,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            } else {
                                MessageState {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.height(10.dp))
                                    Text("Preparando conte\u00FAdo da mensagem\u2026")
                                }
                            }
                        }

                        else -> Text(
                            text = bodyContent,
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                EmailAttachments(
                    attachments = attachments,
                    email = email,
                    mailService = mailService,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
        }
        }

        if (showReplyFab) {
            FloatingActionButton(
                onClick = onReply,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = emailReplyIcon(),
                    contentDescription = "Responder"
                )
            }
        }
    }
}

@Composable
private fun MessageState(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}

private fun emailBackIcon(): androidx.compose.ui.graphics.vector.ImageVector =
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "EmailBack",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(15f, 18f)
            lineTo(9f, 12f)
            lineTo(15f, 6f)
        }
    }.build()

private fun emailEditIcon(): androidx.compose.ui.graphics.vector.ImageVector =
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "EmailEditDraft",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        ) {
            moveTo(4f, 20f)
            lineTo(8f, 19.2f)
            lineTo(19.3f, 7.9f)
            curveTo(20.3f, 6.9f, 20.3f, 5.3f, 19.3f, 4.3f)
            curveTo(18.3f, 3.3f, 16.7f, 3.3f, 15.7f, 4.3f)
            lineTo(4.4f, 15.6f)
            lineTo(4f, 20f)
            close()
            moveTo(14.6f, 5.4f)
            lineTo(18.6f, 9.4f)
        }
    }.build()

private fun emailReplyIcon(): androidx.compose.ui.graphics.vector.ImageVector =
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "EmailReply",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(Color.Black)) {
            moveTo(10f, 9f)
            lineTo(5f, 13f)
            lineTo(10f, 17f)
            lineTo(10f, 14f)
            curveTo(14.2f, 14f, 17.1f, 15.6f, 19f, 19f)
            curveTo(18.4f, 12.8f, 15.4f, 9f, 10f, 9f)
            close()
        }
    }.build()
