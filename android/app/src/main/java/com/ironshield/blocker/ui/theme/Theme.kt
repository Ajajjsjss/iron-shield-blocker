package com.ironshield.blocker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ShieldColors {
    // Deep OLED obsidian palette
    val Background = Color(0xFF06080D)
    val Surface = Color(0xFF0E131D)
    val SurfaceElevated = Color(0xFF151D2B)
    val SurfaceHighest = Color(0xFF1C2638)
    val Border = Color(0xFF1F2A3E)
    val BorderStrong = Color(0xFF2D3C57)

    // Tactical accents
    val Crimson = Color(0xFFF43F5E)
    val CrimsonSoft = Color(0xFF33111C)
    val CrimsonDark = Color(0xFF881337)

    val Emerald = Color(0xFF10B981)
    val EmeraldSoft = Color(0xFF0A2921)
    val EmeraldDark = Color(0xFF064E3B)

    val Amber = Color(0xFFF59E0B)
    val AmberSoft = Color(0xFF2D1E07)
    val AmberDark = Color(0xFF78350F)

    val Sky = Color(0xFF38BDF8)
    val SkySoft = Color(0xFF0C2233)

    // Typography hierarchy
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFA3B1C6)
    val TextMuted = Color(0xFF64748B)
}

private val IronShieldTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 23.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.4).sp,
        color = ShieldColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp,
        color = ShieldColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
        color = ShieldColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = ShieldColors.TextMuted
    )
)

private val IronShieldColorScheme = darkColorScheme(
    primary = ShieldColors.Crimson,
    onPrimary = Color.White,
    secondary = ShieldColors.Emerald,
    onSecondary = Color(0xFF03140E),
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
        typography = IronShieldTypography,
        content = content
    )
}
