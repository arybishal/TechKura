package com.arybishal.techkura.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Prototype A — Light Editorial lock: white/grey, deep navy masthead, one red accent. */
object TK {
    val Navy = Color(0xFF0E2A47)
    val NavyDark = Color(0xFF0A1F36)
    val Red = Color(0xFFD7263D)
    val Bg = Color(0xFFF4F5F7)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF17202B)
    val Muted = Color(0xFF66727F)
    val Hairline = Color(0xFFE2E6EB)
    val ChipBg = Color(0xFFEDF0F4)
    val Green = Color(0xFF1E7B45)
    val Amber = Color(0xFF9A6B00)
}

@Composable
fun TechKuraTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = TK.Navy, onPrimary = Color.White,
        secondary = TK.Red, onSecondary = Color.White,
        background = TK.Bg, onBackground = TK.Ink,
        surface = TK.Card, onSurface = TK.Ink,
        surfaceVariant = TK.ChipBg, onSurfaceVariant = TK.Muted,
        outline = TK.Hairline,
    )
    val type = Typography(
        headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp),
        titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.8.sp),
    )
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
