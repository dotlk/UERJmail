package com.uerjmail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.uerjmail.domain.model.EmailMessage

@Composable
internal fun EmailMessageRow(
    message: EmailMessage,
    isSelected: Boolean,
    isBulkActionLoading: Boolean,
    attachmentIcon: ImageVector,
    favoriteErrorMessage: String?,
    isFavoriteLoading: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeselect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics {
                stateDescription = if (message.isRead) "Lida" else "Não lida"
            }
            .combinedClickable(
                enabled = !isBulkActionLoading,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(
                alpha = if (message.isRead) 0.78f else 0.62f
            )
        ),
        color = if (message.isRead) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (isSelected) {
                Checkbox(
                    checked = true,
                    onCheckedChange = { checked -> if (!checked) onDeselect() },
                    enabled = !isBulkActionLoading,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .semantics {
                            contentDescription = "Desmarcar mensagem: " +
                                message.subject.ifBlank { "Sem assunto" }
                        }
                )
            }
            SenderAvatar(
                name = message.senders.firstOrNull()?.name,
                email = message.senders.firstOrNull()?.email,
                size = 42.dp,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Box(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = message.senders.firstOrNull()?.name
                            ?: message.senders.firstOrNull()?.email
                            ?: "Remetente desconhecido",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 48.dp),
                        style = if (message.isRead) MaterialTheme.typography.bodyMedium
                            else MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = message.subject.ifBlank { "(Sem assunto)" },
                        style = if (message.isRead) MaterialTheme.typography.bodyMedium
                            else MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.hasAttachment) {
                            Icon(
                                imageVector = attachmentIcon,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 4.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (message.hasAttachment) "Anexo" else "Toque para abrir mensagem",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!message.isRead) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .width(7.dp)
                                    .height(7.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message.relativeDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    favoriteErrorMessage?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                FavoriteButton(
                    isFavorite = message.isFlagged,
                    isLoading = isFavoriteLoading,
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = (-14).dp)
                )
            }
        }
    }
}
