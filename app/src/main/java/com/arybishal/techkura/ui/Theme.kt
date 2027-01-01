package com.arybishal.techkura.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * TechKura light/white editorial + iPhone Liquid Glass (v2.2.0):
 * blue accent everywhere, red kept for the logo (and unread badge) only.
 */
object TK {
    val Navy = Color(0xFF0E2A47)
    val NavyDark = Color(0xFF0A1F36)
    val Accent = GlassTokens.Accent
    val Red = Color(0xFFD7263D)
    val Bg = Color(0xFFF2F2F7)          // iOS grouped background
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF111114)
    val Muted = Color(0xFF5A5A62) // darkened v2.3.0: >=4.5:1 on Bg at 12.5sp
    val Hairline = Color(0x1F000000)
    val ChipBg = Color(0xFFEDF0F4)
    val Green = Color(0xFF1E7B45)
    val Amber = Color(0xFF9A6B00)
}

@Composable
fun TechKuraTheme(
    glassEnabled: Boolean = true,
    glassIntensity: Float = 1f,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemReduced = systemReducedMotion()
    // Dialogs/sheets/menus inherit glass tint via the color scheme
    // (separate windows: tint only, never drawBackdrop — kit rule).
    val glassContainer =
        GlassTokens.GlassSurface.copy(alpha = GlassTokens.DialogAlpha)
    val scheme = lightColorScheme(
        primary = TK.Accent, onPrimary = Color.White,
        secondary = TK.Accent, onSecondary = Color.White,
        background = TK.Bg, onBackground = TK.Ink,
        surface = glassContainer, onSurface = TK.Ink,
        surfaceContainer = glassContainer,
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainerHigh = glassContainer,
        surfaceVariant = TK.ChipBg, onSurfaceVariant = TK.Muted,
        outline = TK.Hairline,
    )
    val type = Typography(
        headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.1).sp),
        titleSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
        labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.8.sp),
    )
    CompositionLocalProvider(
        LocalGlassConfig provides GlassConfig(glassEnabled, glassIntensity),
        LocalReducedMotion provides (reducedMotion || systemReduced),
    ) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
