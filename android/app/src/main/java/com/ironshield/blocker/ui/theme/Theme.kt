package com.ironshield.blocker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ShieldColors {
    val Background = Color(0xFF090C12)
    val Surface = Color(0xFF111722)
    val SurfaceElevated = Color(0xFF1A2333)
    val Border = Color(0xFF253248)
    val Crimson = Color(0xFFE11D48)
    val CrimsonDark = Color(0xFF881337)
    val Emerald = Color(0xFF10B981)
    val EmeraldDark = Color(0xFF064E3B)
    val Amber = Color(0xFFF59E0B)
    val AmberDark = Color(0xFF78350F)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val IronShieldColorScheme = darkColorScheme(
    primary = ShieldColors.Crimson,
    onPrimary = Color.White,
    secondary = ShieldColors.Emerald,
    onSecondary = Color.Black,
    tertiary = ShieldColors.Amber,
    background = ShieldColors.Background,
    onBackground = ShieldColors.TextPrimary,
    surface = ShieldColors.Surface,
    onSurface = ShieldColors.TextPrimary,
    surfaceVariant = ShieldColors.SurfaceElevated,
    onSurfaceVariant = ShieldColors.TextSecondary,
    outline = ShieldColors.Border,
    error = ShieldColors.Crimson
)

@Composable
fun IronShieldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IronShieldColorScheme,
        content = content
    )
}
