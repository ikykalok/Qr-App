package com.ikylalok.qr.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ikylalok.qr.R

object QrColors {
    val Ink = Color(0xFF111111)
    val InkHover = Color(0xFF2A2A2A)
    val Bone = Color(0xFFF2EEE8)
    val Muted = Color(0xFF625E6A)
    val Lilac = Color(0xFFE0DDEB)
    val Panel = Color(0xFFF6F5F9)
    val ControlSurface = Color(0xFFEAE6F2)
    val SliderFill = Color(0xFFD6D0E3)
    val Line = Color(0xFFDEDBE5)
    val White = Color(0xFFFFFFFF)
    val DarkSurface = Color(0xFF141416)
    val DarkMuted = Color(0xFFA7A4B0)
    val DarkBody = Color(0xFFD5D1DC)
    val ErrorRed = Color(0xFF9A2B2B)
    val ErrorBorder = Color(0xFFD9434F)
    val ErrorBg = Color(0xFFFDEAEA)
    val WarnAmber = Color(0xFF7A5308)
    val WarnBg = Color(0xFFFEF4DC)
}

val GeneralSansFontFamily = FontFamily(
    Font(R.font.general_sans_regular, FontWeight.Normal),
    Font(R.font.general_sans_medium, FontWeight.Medium),
    Font(R.font.general_sans_semibold, FontWeight.SemiBold),
    Font(R.font.general_sans_bold, FontWeight.Bold),
)

private val QrColorScheme = lightColorScheme(
    primary = QrColors.Ink,
    onPrimary = QrColors.Bone,
    secondary = QrColors.Muted,
    onSecondary = QrColors.White,
    background = QrColors.Lilac,
    onBackground = QrColors.Ink,
    surface = QrColors.Panel,
    onSurface = QrColors.Ink,
    surfaceVariant = QrColors.ControlSurface,
    onSurfaceVariant = QrColors.Muted,
    outline = QrColors.Line,
    error = QrColors.ErrorBorder,
)

private val QrTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = GeneralSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 44.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.04).em,
    ),
    headlineMedium = TextStyle(
        fontFamily = GeneralSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.02).em,
    ),
    bodyLarge = TextStyle(
        fontFamily = GeneralSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.01).em,
    ),
    bodyMedium = TextStyle(
        fontFamily = GeneralSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.01).em,
    ),
    labelMedium = TextStyle(
        fontFamily = GeneralSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.04.em,
        fontFeatureSettings = "tnum",
    ),
)

fun monoTextStyle(
    size: TextUnit = 12.sp,
    weight: FontWeight = FontWeight.Medium,
    color: Color = QrColors.Ink,
): TextStyle = TextStyle(
    fontFamily = GeneralSansFontFamily,
    fontWeight = weight,
    fontSize = size,
    lineHeight = size * 1.35f,
    letterSpacing = 0.04.em,
    fontFeatureSettings = "tnum",
    color = color,
)

@Composable
fun QrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = QrColorScheme,
        typography = QrTypography,
        content = content,
    )
}
