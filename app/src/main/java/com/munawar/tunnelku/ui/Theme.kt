package com.munawar.tunnelku.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palet gelap minimalis TunnelKu
val Bg = Color(0xFF0E1116)
val Surface = Color(0xFF161B22)
val SurfaceAlt = Color(0xFF1D242E)
val Accent = Color(0xFF5B7CFA)
val TextMain = Color(0xFFE6EAF2)
val TextDim = Color(0xFF9AA5B1)
val Ok = Color(0xFF34D399)
val Danger = Color(0xFFF87171)
val Stroke = Color(0xFF232A35)

private val TunnelKuColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Accent,
    onSecondary = Color.White,
    background = Bg,
    onBackground = TextMain,
    surface = Surface,
    onSurface = TextMain,
    surfaceVariant = SurfaceAlt,
    onSurfaceVariant = TextDim,
    outline = Stroke,
    error = Danger,
    onError = Color.White
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TunnelKuColors, content = content)
}
