package com.shizuku.nettvremote.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shizuku.nettvremote.R

/*
 * "Tungsten": the room is dark and the TV is the bright thing in it. Everything is a warm
 * near-black, with one lamp-coloured light for what matters most. There is no light theme on
 * purpose, and no blue, which is hardest on eyes used to the dark.
 */
private val colors = darkColorScheme(
    primary = Color(0xFFFFB65C),
    onPrimary = Color(0xFF2A1800),
    primaryContainer = Color(0xFF3D2C17), // selected things
    onPrimaryContainer = Color(0xFFFFCB8F),
    secondaryContainer = Color(0xFF3D2C17),
    onSecondaryContainer = Color(0xFFFFCB8F),
    background = Color(0xFF0F0D0B),
    onBackground = Color(0xFFF4EDE4),
    surface = Color(0xFF0F0D0B),
    onSurface = Color(0xFFF4EDE4),
    onSurfaceVariant = Color(0xFFBAAE9F),
    surfaceContainerLowest = Color(0xFF0A0907),
    surfaceContainerLow = Color(0xFF1A1714), // sheets and cards
    surfaceContainer = Color(0xFF1A1714),
    surfaceContainerHigh = Color(0xFF27231E), // keys
    surfaceContainerHighest = Color(0xFF40382F), // keys while pressed
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF4EDE4),
    inverseOnSurface = Color(0xFF1A1714),
    inversePrimary = Color(0xFF7A4B00),
    outline = Color(0xFF7D7265),
    outlineVariant = Color(0xFF3A342D),
    error = Color(0xFFFFA48F),
    onError = Color(0xFF3B0D03),
    errorContainer = Color(0xFF3A211B),
    onErrorContainer = Color(0xFFFFD3C8),
)

val ConnectedGreen = Color(0xFF9CCB8A)

/** Lexend was drawn for quick reading, which is what a glance down from the TV is. */
private val lexend = FontFamily(
    Font(R.font.lexend_regular, FontWeight.Normal),
    Font(R.font.lexend_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = lexend, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val typography = Typography(
    headlineMedium = style(26, 33, FontWeight.SemiBold), // page titles
    titleLarge = style(20, 27, FontWeight.SemiBold), // card titles, OK
    titleMedium = style(16, 22, FontWeight.SemiBold), // section titles, tiles
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24),
    bodyMedium = style(14, 21),
    bodySmall = style(13, 18),
    labelLarge = style(15, 20, FontWeight.SemiBold), // buttons
    labelMedium = style(12, 16), // under icons
    labelSmall = style(12, 16),
)

/** Keys and cards. Only OK and the arrow ring are round, so the thumb can tell them apart. */
val KeyShape = RoundedCornerShape(22.dp)
val CardShape = RoundedCornerShape(26.dp)

@Composable
fun RemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
