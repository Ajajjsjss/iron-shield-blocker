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
    // Opal Focus ultra-minimalist obsidian palette
    val Background = Color(0xFF050507)
    val Surface = Color(0xFF0D0E14)
    val SurfaceElevated = Color(0xFF141620)
    val SurfaceHighest = Color(0xFF1B1E2B)
    val Border = Color(0x1CFFFFFF) // Crisp crystalline hairline border (~11% white)
    val BorderStrong = Color(0x33FFFFFF) // ~20% white

    // Opal gem & focus accents
    val OpalIndigo = Color(0xFF8B7CFF)
    val OpalIndigoSoft = Color(0xFF1A1633)
    val OpalAurora = Color(0xFF38BDF8)

    val Crimson = Color(0xFFFB7185)
    val CrimsonSoft = Color(0xFF2B1119)
    val CrimsonDark = Color(0xFF881337)

    val Emerald = Color(0xFF34D399)
    val EmeraldSoft = Color(0xFF0B241C)
    val EmeraldDark = Color(0xFF064E3B)

    val Amber = Color(0xFFFBBF24)
    val AmberSoft = Color(0xFF291D08)
    val AmberDark = Color(0xFF78350F)

    val Sky = Color(0xFF38BDF8)
    val SkySoft = Color(0xFF0C2030)

    // Clean high-contrast typography hierarchy
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFA6B0C3)
    val TextMuted = Color(0xFF6B7280)
}

private val IronShieldTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        color = ShieldColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = ShieldColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
        color = ShieldColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = ShieldColors.TextMuted
    )
)

private val IronShieldColorScheme = darkColorScheme(
    primary = ShieldColors.OpalIndigo,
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
