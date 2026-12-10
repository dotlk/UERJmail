
package com.uerjmail.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun HtmlEmailViewer(
    html: String,
    modifier: Modifier
) {
    Text(
        text = "A visualização HTML ainda não foi implementada nesta plataforma.",
        modifier = modifier
    )
}
