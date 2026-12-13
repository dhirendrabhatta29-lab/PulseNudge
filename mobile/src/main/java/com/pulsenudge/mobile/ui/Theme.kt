package com.pulsenudge.mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgCanvas = Color(0xFF09090B)
val SurfaceCard = Color(0xFF131316)
val SurfaceElevated = Color(0xFF1C1C21)
val SurfaceTrack = Color(0xFF26262C)
val DividerHairline = Color(0xFF1E1E24)

val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF8E8E93)
val TextMuted = Color(0xFF52525B)

val AccentSky = Color(0xFF38BDF8)
val AccentMint = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentRose = Color(0xFFFB7185)
val AccentViolet = Color(0xFFA78BFA)
val AccentTeal = Color(0xFF2DD4BF)

private val PulseMatteColors = darkColorScheme(
    primary = AccentSky,
    secondary = AccentMint,
    tertiary = AccentViolet,
    background = BgCanvas,
    surface = SurfaceCard,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color(0xFF09090B),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    outline = DividerHairline
)

@Composable
fun PulseNudgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseMatteColors,
        content = content
    )
}
