package com.uerjmail.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberComposeAttachmentPicker(
    onFilesPicked: (List<ComposeAttachmentFile>) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnFilesPicked by rememberUpdatedState(onFilesPicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult

        coroutineScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    uris.map { uri -> readComposeAttachment(context, uri) }
                }
            }

            result.onSuccess(currentOnFilesPicked).onFailure { exception ->
                Toast.makeText(
                    context,
                    exception.message ?: "Não foi possível carregar os arquivos selecionados.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    return remember(launcher) {
        { launcher.launch(arrayOf("*/*")) }
    }
}

private fun readComposeAttachment(
    context: Context,
    uri: Uri
): ComposeAttachmentFile {
    val resolver = context.contentResolver
    var filename = uri.lastPathSegment?.substringAfterLast('/')
        ?.takeIf(String::isNotBlank)
        ?: "anexo"
    var reportedSize: Long? = null

    resolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                cursor.getString(nameIndex)
                    ?.takeIf(String::isNotBlank)
                    ?.let { filename = it }
            }
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                reportedSize = cursor.getLong(sizeIndex).takeIf { it >= 0L }
            }
        }
    }

    val bytes = resolver.openInputStream(uri)?.use { input ->
        input.readBytes()
    } ?: throw IllegalStateException("Não foi possível abrir o arquivo $filename.")

    if (reportedSize != null && reportedSize != bytes.size.toLong()) {
        throw IllegalStateException("Não foi possível ler o arquivo $filename por completo.")
    }

    return ComposeAttachmentFile(
        filename = filename,
        mimeType = resolver.getType(uri)?.takeIf(String::isNotBlank)
            ?: "application/octet-stream",
        sizeBytes = bytes.size.toLong(),
        bytes = bytes,
        sourceUri = uri.toString()
    )
}
