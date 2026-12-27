
package com.uerjmail.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun HtmlEmailViewer(
    html: String,
    darkTheme: Boolean,
    relativeResourceBaseUrl: String?,
    modifier: Modifier = Modifier
)
