package com.re4mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Re4Colors {
    val Obsidian = Color(0xFF0A0B0D)
    val SurfaceDark = Color(0xFF13151A)
    val SurfaceCard = Color(0xFF1B1E25)
    val SurfaceBorder = Color(0xFF2B2F39)
    val Crimson = Color(0xFF9E1B1B)
    val CrimsonBright = Color(0xFFC72B2B)
    val Amber = Color(0xFFC89B3C)
    val AmberSoft = Color(0xFFE0BA63)
    val FogWhite = Color(0xFFECEEF2)
    val MutedGray = Color(0xFF98A0AD)
    val SuccessGreen = Color(0xFF4CAF50)
    val WarnOrange = Color(0xFFE69A28)
}

private val DarkScheme = darkColorScheme(
    primary = Re4Colors.CrimsonBright,
    onPrimary = Re4Colors.FogWhite,
    secondary = Re4Colors.Amber,
    onSecondary = Re4Colors.Obsidian,
    background = Re4Colors.Obsidian,
    onBackground = Re4Colors.FogWhite,
    surface = Re4Colors.SurfaceDark,
    onSurface = Re4Colors.FogWhite,
    surfaceVariant = Re4Colors.SurfaceCard,
    onSurfaceVariant = Re4Colors.MutedGray,
    outline = Re4Colors.SurfaceBorder,
    error = Color(0xFFEF5350),
)

private val Re4Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        letterSpacing = 3.sp,
        color = Re4Colors.FogWhite,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = 0.8.sp,
        color = Re4Colors.FogWhite,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = Re4Colors.FogWhite,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Re4Colors.MutedGray,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.8.sp,
    ),
)

@Composable
fun Re4Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = Re4Typography,
        content = content,
    )
}
