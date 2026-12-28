package com.uerjmail.ui

import androidx.compose.runtime.Composable

@Composable
actual fun rememberComposeAttachmentPicker(
    onFilesPicked: (List<ComposeAttachmentFile>) -> Unit
): () -> Unit = { }
