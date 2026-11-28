package com.example.mindarena.ludo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Exact Royal Ludo Online design tokens synced automatically with KUSHWANTA's Light/Dark theme.
 * Dark Mode:  #0B0C10 / #151820 / #1C222B / #00FFCC / #FFD700
 * Light Mode: #F5F7FA / #FFFFFF / #EEF2F6 / #008F79 / #B88A20
 */
@Immutable
data class RoyalLudoColors(
    val isDark: Boolean,
    val background: Color,
    val elevatedSurface: Color,
    val secondaryGlass: Color,
    val accentCyan: Color,
    val goldAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val subtleBorder: Color,
    val accentBorder: Color,
    val goldBorder: Color,
    val boardOuterFrame: Color,
    val boardCellBg: Color,
    val boardCellBorder: Color,
    val boardSafeStarBg: Color,
    val onAccent: Color,
    val onGold: Color,
    val danger: Color,
    val onlineGreen: Color,
    val offlineGray: Color
) {
    fun tokenColor(tokenColor: LudoTokenColor): Color = Color(tokenColor.primaryHex)
    fun tokenGlow(tokenColor: LudoTokenColor): Color = Color(tokenColor.glowHex)
    fun tokenBaseTint(tokenColor: LudoTokenColor): Color =
        if (isDark) Color(tokenColor.darkTintHex) else Color(tokenColor.primaryHex).copy(alpha = 0.16f)
}

private val DarkRoyalLudoColors = RoyalLudoColors(
    isDark = true,
    background = Color(0xFF0B0C10),
    elevatedSurface = Color(0xFF151820),
    secondaryGlass = Color(0xFF1C222B),
    accentCyan = Color(0xFF00FFCC),
    goldAccent = Color(0xFFFFD700),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    subtleBorder = Color(0xFF28313E),
    accentBorder = Color(0x5500FFCC),
    goldBorder = Color(0x66FFD700),
    boardOuterFrame = Color(0xFF131720),
    boardCellBg = Color(0xFF181D27),
    boardCellBorder = Color(0xFF2B3444),
    boardSafeStarBg = Color(0xFF202838),
    onAccent = Color(0xFF061512),
    onGold = Color(0xFF1C1300),
    danger = Color(0xFFFF4D5E),
    onlineGreen = Color(0xFF00E699),
    offlineGray = Color(0xFF64748B)
)

private val LightRoyalLudoColors = RoyalLudoColors(
    isDark = false,
    background = Color(0xFFF5F7FA),
    elevatedSurface = Color(0xFFFFFFFF),
    secondaryGlass = Color(0xFFEEF2F6),
    accentCyan = Color(0xFF008F79),
    goldAccent = Color(0xFFB88A20),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    subtleBorder = Color(0xFFD5DCE6),
    accentBorder = Color(0x55008F79),
    goldBorder = Color(0x66B88A20),
    boardOuterFrame = Color(0xFFE3E8F0),
    boardCellBg = Color(0xFFFFFFFF),
    boardCellBorder = Color(0xFFCBD5E1),
    boardSafeStarBg = Color(0xFFF1F5F9),
    onAccent = Color(0xFFFFFFFF),
    onGold = Color(0xFFFFFFFF),
    danger = Color(0xFFD92D3E),
    onlineGreen = Color(0xFF059669),
    offlineGray = Color(0xFF94A3B8)
)

object RoyalLudoTheme {
    val colors: RoyalLudoColors
        @Composable
        @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) DarkRoyalLudoColors else LightRoyalLudoColors
}
