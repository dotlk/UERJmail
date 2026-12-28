package com.uerjmail.ui

import androidx.compose.runtime.Composable

data class ComposeAttachmentFile(
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long,
    val bytes: ByteArray,
    val sourceUri: String? = null
)

@Composable
expect fun rememberComposeAttachmentPicker(
    onFilesPicked: (List<ComposeAttachmentFile>) -> Unit
): () -> Unit
