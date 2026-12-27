package com.uerjmail.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

@Composable
fun DeleteMessageButton(
    isInTrash: Boolean,
    isLoading: Boolean,
    onConfirmDelete: () -> Unit
) {
    var showConfirmation by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showConfirmation = true },
        enabled = !isLoading
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = deleteMessageIcon(),
                contentDescription = if (isInTrash) {
                    "Excluir mensagem permanentemente"
                } else {
                    "Mover mensagem para a Lixeira"
                },
                tint = MaterialTheme.colorScheme.error
            )
        }
    }

    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = {
                Text(if (isInTrash) "Excluir permanentemente?" else "Mover para a Lixeira?")
            },
            text = {
                Text(
                    if (isInTrash) {
                        "Esta mensagem será excluída permanentemente e não poderá ser restaurada."
                    } else {
                        "A mensagem será movida para a Lixeira."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmation = false
                        onConfirmDelete()
                    }
                ) {
                    Text(if (isInTrash) "Excluir permanentemente" else "Mover para a Lixeira")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun deleteMessageIcon(): ImageVector = ImageVector.Builder(
    name = "DeleteMessage",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
    ) {
        moveTo(3f, 6f)
        lineTo(21f, 6f)
        moveTo(8f, 6f)
        lineTo(8f, 4f)
        lineTo(16f, 4f)
        lineTo(16f, 6f)
        moveTo(19f, 6f)
        lineTo(18f, 20f)
        lineTo(6f, 20f)
        lineTo(5f, 6f)
        moveTo(10f, 10f)
        lineTo(10f, 16f)
        moveTo(14f, 10f)
        lineTo(14f, 16f)
    }
}.build()
