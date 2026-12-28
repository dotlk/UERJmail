package com.uerjmail.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun ComposeEmailScreen(
    fromAddress: String,
    to: String,
    cc: String,
    bcc: String,
    subject: String,
    body: String,
    isSending: Boolean,
    errorMessage: String?,
    isEditingDraft: Boolean = false,
    hasUnsavedChanges: Boolean,
    onCancel: () -> Unit,
    onToChange: (String) -> Unit,
    onCcChange: (String) -> Unit,
    onBccChange: (String) -> Unit,
    onSubjectChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onBack: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCc by remember { mutableStateOf(cc.isNotBlank()) }
    var showBcc by remember { mutableStateOf(bcc.isNotBlank()) }
    var showCancelConfirmation by remember { mutableStateOf(false) }
    val hasRecipients = to.isNotBlank() || cc.isNotBlank() || bcc.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, enabled = !isSending) {
                Icon(
                    imageVector = composeBackIcon(),
                    contentDescription = "Voltar para a caixa de mensagens"
                )
            }
            Text(
                text = if (isEditingDraft) "Editar rascunho" else "Nova mensagem",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSending) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .size(24.dp),
                    strokeWidth = 2.dp
                )
            } else {
                TextButton(
                    onClick = {
                        if (hasUnsavedChanges) showCancelConfirmation = true else onCancel()
                    }
                ) {
                    Text("Cancelar")
                }
                TextButton(
                    onClick = onSend,
                    enabled = hasRecipients
                ) {
                    Icon(
                        imageVector = composeSendIcon(),
                        contentDescription = null,
                        tint = if (hasRecipients) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.size(4.dp))
                    Text("Enviar")
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "De",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = fromAddress.ifBlank { "Conta institucional" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = to,
                    onValueChange = onToChange,
                    modifier = Modifier.weight(1f),
                    label = { Text("Para") },
                    enabled = !isSending,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    )
                )
                Column(horizontalAlignment = Alignment.End) {
                    if (!showCc) {
                        TextButton(onClick = { showCc = true }, enabled = !isSending) {
                            Text("Cc")
                        }
                    }
                    if (!showBcc) {
                        TextButton(onClick = { showBcc = true }, enabled = !isSending) {
                            Text("Cco")
                        }
                    }
                }
            }

            if (showCc || cc.isNotBlank()) {
                RecipientField(
                    label = "Cc",
                    value = cc,
                    enabled = !isSending,
                    onValueChange = onCcChange
                )
            }
            if (showBcc || bcc.isNotBlank()) {
                RecipientField(
                    label = "Cco",
                    value = bcc,
                    enabled = !isSending,
                    onValueChange = onBccChange
                )
            }

            OutlinedTextField(
                value = subject,
                onValueChange = onSubjectChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Assunto") },
                enabled = !isSending,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )

            OutlinedTextField(
                value = body,
                onValueChange = onBodyChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp),
                label = { Text("Escreva seu e-mail") },
                enabled = !isSending,
                minLines = 12,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Default
                )
            )

            errorMessage?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showCancelConfirmation) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmation = false },
            title = {
                Text(if (isEditingDraft) "Descartar alterações?" else "Cancelar mensagem?")
            },
            text = {
                Text(
                    if (isEditingDraft) {
                        "As alterações não salvas serão descartadas.\nO rascunho original será mantido."
                    } else {
                        "A mensagem será descartada e não será salva nos Rascunhos."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirmation = false
                        onCancel()
                    }
                ) {
                    Text("Descartar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirmation = false }) {
                    Text("Continuar escrevendo")
                }
            }
        )
    }
}

@Composable
private fun RecipientField(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        )
    )
}

private fun composeBackIcon(): ImageVector = ImageVector.Builder(
    name = "ComposeBack",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
    ) {
        moveTo(15f, 18f)
        lineTo(9f, 12f)
        lineTo(15f, 6f)
    }
}.build()

private fun composeSendIcon(): ImageVector = ImageVector.Builder(
    name = "ComposeSend",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black)) {
        moveTo(2f, 21f)
        lineTo(23f, 12f)
        lineTo(2f, 3f)
        lineTo(2f, 10f)
        lineTo(17f, 12f)
        lineTo(2f, 14f)
        close()
    }
}.build()
