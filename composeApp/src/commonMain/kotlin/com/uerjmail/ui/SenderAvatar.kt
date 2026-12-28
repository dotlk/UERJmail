package com.uerjmail.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp

@Composable
fun SenderAvatar(
    name: String?,
    email: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val displayName = name?.trim().orEmpty()
    val address = email?.trim().orEmpty()
    val identity = address.lowercase()
        .ifBlank { displayName.lowercase() }
        .ifBlank { "unknown-sender" }
    val initial = displayName.ifBlank { address }
        .firstOrNull()
        ?.uppercaseChar()
        ?.toString()
        ?: "?"

    val colors = MaterialTheme.colorScheme
    val avatarPalette = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.secondaryContainer to colors.onSecondaryContainer,
        colors.tertiaryContainer to colors.onTertiaryContainer,
        colors.errorContainer to colors.onErrorContainer,
        colors.surfaceVariant to colors.onSurfaceVariant
    )
    val paletteIndex = (identity.hashCode() and Int.MAX_VALUE) % avatarPalette.size
    val (containerColor, contentColor) = avatarPalette[paletteIndex]

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
    }
}
