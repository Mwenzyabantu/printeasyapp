package com.printeasy.desktop.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Dual-mode calibrated design tokens inspired by Linear, Raycast, Arc, Stripe,
 * and Windows 11 Fluent Design. Provides hairline borders, subtle tonal elevation,
 * semantic status tints, and crisp typography hierarchy for both Light & Dark themes.
 */
@Immutable
data class PrintEasyTokens(
    val isDark: Boolean,
    val appCanvas: Color,
    val chromeBg: Color,
    val sidebarBg: Color,
    val cardBg: Color,
    val cardHover: Color,
    val elevatedBg: Color,
    val subtleBg: Color,
    val hairline: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val brand: Color,
    val brandHover: Color,
    val brandSoft: Color,
    val onBrand: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val purple: Color,
    val purpleSoft: Color,
    val teal: Color,
    val tealSoft: Color,
    val navActiveBg: Color,
    val navActiveText: Color,
    val navHoverBg: Color,
    val shadowColor: Color,
)

private val LightTokens = PrintEasyTokens(
    isDark = false,
    appCanvas = Color(0xFFF6F8FB),
    chromeBg = Color(0xFFEDF2F7),
    sidebarBg = Color(0xFFEFF3F8),
    cardBg = Color(0xFFFFFFFF),
    cardHover = Color(0xFFF8FAFC),
    elevatedBg = Color(0xFFF1F5F9),
    subtleBg = Color(0xFFF4F6FA),
    hairline = Color(0xFFE2E8F0),
    borderStrong = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    brand = Color(0xFF1D4ED8),
    brandHover = Color(0xFF1E40AF),
    brandSoft = Color(0xFFEFF6FF),
    onBrand = Color.White,
    success = Color(0xFF059669),
    successSoft = Color(0xFFECFDF5),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFFFBEB),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    purple = Color(0xFF7C3AED),
    purpleSoft = Color(0xFFF5F3FF),
    teal = Color(0xFF0D9488),
    tealSoft = Color(0xFFF0FDFA),
    navActiveBg = Color(0xFFFFFFFF),
    navActiveText = Color(0xFF1D4ED8),
    navHoverBg = Color(0xFFE4EBF3),
    shadowColor = Color(0x140F172A),
)

private val DarkTokens = PrintEasyTokens(
    isDark = true,
    appCanvas = Color(0xFF0C111D),
    chromeBg = Color(0xFF080C15),
    sidebarBg = Color(0xFF090D16),
    cardBg = Color(0xFF131B2E),
    cardHover = Color(0xFF18223A),
    elevatedBg = Color(0xFF1A243B),
    subtleBg = Color(0xFF101727),
    hairline = Color(0xFF1E2A42),
    borderStrong = Color(0xFF2E3F60),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    brand = Color(0xFF60A5FA),
    brandHover = Color(0xFF93C5FD),
    brandSoft = Color(0xFF172554),
    onBrand = Color(0xFF080C15),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF064E3B),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF451A03),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF450A0A),
    purple = Color(0xFFA78BFA),
    purpleSoft = Color(0xFF2E1065),
    teal = Color(0xFF2DD4BF),
    tealSoft = Color(0xFF115E59),
    navActiveBg = Color(0xFF1A243B),
    navActiveText = Color(0xFF60A5FA),
    navHoverBg = Color(0xFF131B2E),
    shadowColor = Color(0x40000000),
)

val LocalPrintEasyTokens = staticCompositionLocalOf { LightTokens }

object PrintEasyTheme {
    val tokens: PrintEasyTokens
        @Composable
        get() = LocalPrintEasyTokens.current
}

private val DesktopLightScheme = lightColorScheme(
    primary = LightTokens.brand,
    onPrimary = LightTokens.onBrand,
    primaryContainer = LightTokens.brandSoft,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = LightTokens.teal,
    onSecondary = Color.White,
    secondaryContainer = LightTokens.tealSoft,
    onSecondaryContainer = Color(0xFF115E59),
    background = LightTokens.appCanvas,
    surface = LightTokens.cardBg,
    surfaceVariant = LightTokens.elevatedBg,
    onBackground = LightTokens.textPrimary,
    onSurface = LightTokens.textPrimary,
    onSurfaceVariant = LightTokens.textSecondary,
    outline = LightTokens.borderStrong,
    outlineVariant = LightTokens.hairline,
    error = LightTokens.danger,
    errorContainer = LightTokens.dangerSoft,
    onErrorContainer = Color(0xFF991B1B),
)

private val DesktopDarkScheme = darkColorScheme(
    primary = DarkTokens.brand,
    onPrimary = DarkTokens.onBrand,
    primaryContainer = DarkTokens.brandSoft,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = DarkTokens.teal,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = DarkTokens.tealSoft,
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = DarkTokens.appCanvas,
    surface = DarkTokens.cardBg,
    surfaceVariant = DarkTokens.elevatedBg,
    onBackground = DarkTokens.textPrimary,
    onSurface = DarkTokens.textPrimary,
    onSurfaceVariant = DarkTokens.textSecondary,
    outline = DarkTokens.borderStrong,
    outlineVariant = DarkTokens.hairline,
    error = DarkTokens.danger,
    errorContainer = DarkTokens.dangerSoft,
    onErrorContainer = Color(0xFFFECACA),
)

private val PrintEasyTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

private val PrintEasyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

/**
 * Tabular numeral text style helper so Kwacha amounts, page counts, and timestamps
 * align cleanly in tables, KPI cards, and lists.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Monospace helper for pickup codes (#AB12), pairing codes, LAN URLs, and file paths.
 */
fun TextStyle.mono(): TextStyle = copy(fontFamily = FontFamily.Monospace)

@Composable
fun PrintEasyDesktopTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val tokens = if (darkTheme) DarkTokens else LightTokens
    val scheme = if (darkTheme) DesktopDarkScheme else DesktopLightScheme
    CompositionLocalProvider(LocalPrintEasyTokens provides tokens) {
        MaterialTheme(
            colorScheme = scheme,
            typography = PrintEasyTypography,
            shapes = PrintEasyShapes,
            content = content,
        )
    }
}
