package com.pulsenudge.mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDeep = Color(0xFF0A0A0D)
val SurfaceGlass = Color(0xFF141419)
val SurfaceElevated = Color(0xFF1C1C23)
val SurfaceSubtle = Color(0xFF101014)
val BorderGlass = Color(0x14FFFFFF)
val BorderSpecHighlight = Color(0x22FFFFFF)
val TextPrimary = Color(0xFFF4F4F6)
val TextSecondary = Color(0xFF8E8E98)
val AccentSky = Color(0xFF60B8FF)
val AccentMint = Color(0xFF5CE1A6)
val AccentAmber = Color(0xFFF7C664)
val AccentRose = Color(0xFFFF7E96)

private val PulseStudioColors = darkColorScheme(
    primary = AccentSky,
    secondary = AccentMint,
    tertiary = Color(0xFFB89CFF),
    background = BgDeep,
    surface = SurfaceGlass,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color(0xFF0A0A0D),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    outline = BorderGlass
)

@Composable
fun PulseNudgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseStudioColors,
        content = content
    )
}