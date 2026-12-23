package com.whispercppdemo.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    PARCHMENT("Parşömen"),
    DARK("Gece"),
    LIGHT("Açık"),
}

@Immutable
data class QuranPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val emerald: Color,
    val emeraldContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val crimson: Color,
    val crimsonContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val hintBlue: Color,
    val hintBlueContainer: Color,
    val hiddenPill: Color,
    val hiddenPillBorder: Color,
    val navBarBg: Color,
)

val ParchmentPalette = QuranPalette(
    isDark = false,
    bg = Color(0xFFF5F1E8),
    surface = Color(0xFFFFFDF8),
    surfaceElevated = Color(0xFFFBF8F0),
    border = Color(0xFFE5DFD1),
    ink = Color(0xFF1A2520),
    muted = Color(0xFF6B756E),
    emerald = Color(0xFF0E5E46),
    emeraldContainer = Color(0xFFE3F3EC),
    gold = Color(0xFFB37D24),
    goldContainer = Color(0xFFFAF1DF),
    crimson = Color(0xFFB72B24),
    crimsonContainer = Color(0xFFFCE9E8),
    amber = Color(0xFFB5660D),
    amberContainer = Color(0xFFFFF2DB),
    hintBlue = Color(0xFF265C85),
    hintBlueContainer = Color(0xFFE7F1FA),
    hiddenPill = Color(0xFFECE6D8),
    hiddenPillBorder = Color(0xFFD8D0BE),
    navBarBg = Color(0xFFFFFDF8),
)

val DarkAmoledPalette = QuranPalette(
    isDark = true,
    bg = Color(0xFF0B1210),
    surface = Color(0xFF131E1A),
    surfaceElevated = Color(0xFF1A2823),
    border = Color(0xFF253831),
    ink = Color(0xFFECF3EF),
    muted = Color(0xFF93A69D),
    emerald = Color(0xFF3FD19C),
    emeraldContainer = Color(0xFF143529),
    gold = Color(0xFFE6B65A),
    goldContainer = Color(0xFF332813),
    crimson = Color(0xFFF2736C),
    crimsonContainer = Color(0xFF3D1917),
    amber = Color(0xFFF2B155),
    amberContainer = Color(0xFF3B2911),
    hintBlue = Color(0xFF74B9EE),
    hintBlueContainer = Color(0xFF142A3D),
    hiddenPill = Color(0xFF1D2C26),
    hiddenPillBorder = Color(0xFF2F453D),
    navBarBg = Color(0xFF101916),
)

val LightDayPalette = QuranPalette(
    isDark = false,
    bg = Color(0xFFF6F8F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF2F5F3),
    border = Color(0xFFE2E8E5),
    ink = Color(0xFF15221C),
    muted = Color(0xFF64726B),
    emerald = Color(0xFF0E644A),
    emeraldContainer = Color(0xFFE5F5EE),
    gold = Color(0xFFA8731C),
    goldContainer = Color(0xFFFCF3E1),
    crimson = Color(0xFFC02A22),
    crimsonContainer = Color(0xFFFDEBEB),
    amber = Color(0xFFBA6A0B),
    amberContainer = Color(0xFFFFF3DD),
    hintBlue = Color(0xFF1F5D8C),
    hintBlueContainer = Color(0xFFE7F2FB),
    hiddenPill = Color(0xFFEAEEEC),
    hiddenPillBorder = Color(0xFFD5DDD9),
    navBarBg = Color(0xFFFFFFFF),
)

val LocalQuranPalette = staticCompositionLocalOf { ParchmentPalette }

fun paletteFor(mode: AppThemeMode): QuranPalette = when (mode) {
    AppThemeMode.PARCHMENT -> ParchmentPalette
    AppThemeMode.DARK -> DarkAmoledPalette
    AppThemeMode.LIGHT -> LightDayPalette
}
