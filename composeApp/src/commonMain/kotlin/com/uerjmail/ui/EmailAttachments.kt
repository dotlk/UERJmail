
package com.uerjmail.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uerjmail.domain.model.EmailPart

@Composable
fun EmailAttachments(
    attachments: List<EmailPart>,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty()) return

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "📎",
                    style = MaterialTheme.typography.titleLarge
                )

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = attachment.filename ?: "Arquivo sem nome",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    val details = listOfNotNull(
                        attachment.contentType,
                        attachment.size?.takeIf { it.isNotBlank() }?.let { "$it bytes" }
                    ).joinToString(" · ")

                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HorizontalDivider()
    }
}
