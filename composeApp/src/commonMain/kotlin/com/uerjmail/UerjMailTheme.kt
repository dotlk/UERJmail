package com.uerjmail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme

private val UerjBlue = Color(0xFF1557A0)
private val UerjBlueDark = Color(0xFF103E73)
private val UerjGold = Color(0xFFE7A929)
private val Canvas = Color(0xFFF5F7FB)
private val Ink = Color(0xFF182230)
private val NightCanvas = Color(0xFF101722)
private val NightSurface = Color(0xFF182230)
private val NightInk = Color(0xFFE8EDF4)

private val UerjMailColors = lightColorScheme(
    primary = UerjBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFA),
    onPrimaryContainer = UerjBlueDark,
    secondary = UerjGold,
    onSecondary = Ink,
    background = Canvas,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF526173),
    outline = Color(0xFFBAC5D2),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

@Composable
fun UerjMailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) UerjMailDarkColors else UerjMailColors,
        content = content
    )
}

private val UerjMailDarkColors = darkColorScheme(
    primary = Color(0xFF91BEF5),
    onPrimary = Color(0xFF00315F),
    primaryContainer = Color(0xFF174B7E),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFFFFC85A),
    onSecondary = Color(0xFF3D2A00),
    secondaryContainer = Color(0xFF584000),
    onSecondaryContainer = Color(0xFFFFDFA0),
    background = NightCanvas,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = Color(0xFF293544),
    onSurfaceVariant = Color(0xFFB6C2D0),
    outline = Color(0xFF8492A2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)
