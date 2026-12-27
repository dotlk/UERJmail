
package com.uerjmail.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
actual fun HtmlEmailViewer(
    html: String,
    darkTheme: Boolean,
    relativeResourceBaseUrl: String?,
    modifier: Modifier
) {
    val selectedImage = remember { mutableStateOf<String?>(null) }

    EmailWebView(
        html = html,
        darkTheme = darkTheme,
        relativeResourceBaseUrl = relativeResourceBaseUrl,
        modifier = modifier,
        onImageSelected = { imageUrl ->
            selectedImage.value = imageUrl
        }
    )

    selectedImage.value?.let { imageUrl ->
        ImagePreviewDialog(
            imageUrl = imageUrl,
            onDismiss = { selectedImage.value = null }
        )
    }
}
