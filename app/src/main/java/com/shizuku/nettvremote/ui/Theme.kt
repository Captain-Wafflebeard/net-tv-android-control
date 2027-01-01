package com.shizuku.nettvremote.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val YouTubeRed = Color(0xFFD9302C)

// Always dark: a remote is mostly used in a dim room.
private val colors = darkColorScheme(
    primary = Color(0xFFF2B33D),
    onPrimary = Color(0xFF231800),
    primaryContainer = Color(0xFFF2B33D),
    onPrimaryContainer = Color(0xFF231800),
    background = Color(0xFF12161C),
    onBackground = Color(0xFFE9EDF2),
    surface = Color(0xFF12161C),
    onSurface = Color(0xFFE9EDF2),
    onSurfaceVariant = Color(0xFFA9B4C2),
    surfaceContainer = Color(0xFF1A2029),
    surfaceContainerLow = Color(0xFF1A2029),
    surfaceContainerHigh = Color(0xFF242C38),
    surfaceContainerHighest = Color(0xFF303A49),
    secondaryContainer = Color(0xFF3A3220),
    onSecondaryContainer = Color(0xFFF2B33D),
    outline = Color(0xFF566273),
    error = Color(0xFFFF9B8F),
)

@Composable
fun RemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
