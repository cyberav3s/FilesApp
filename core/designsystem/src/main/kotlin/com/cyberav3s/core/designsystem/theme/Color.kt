package com.cyberav3s.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
class FilesColors(
    val isDark: Boolean,
    val bgApp: Color,
    val surface: Color,
    val tile: Color,
    val tileGlow: Color,
    val chip: Color,
    val iconChip: Color,
    val navBorder: Color,
    val navSelected: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val brand: Color,
    val onBrand: Color,
    val scrim: Color,
    val surfaceHigh: Color,
    val border: Color,
    val danger: Color,
    val success: Color = Color(0xFF16A34A),
)

val DarkFilesColors = FilesColors(
    isDark = true,
    bgApp = Color(0xFF060606),
    surface = Color(0xFF1C1C1C),
    tile = Color(0x40313131),
    tileGlow = Color(0x40313131),
    chip = Color(0x40313131),
    iconChip = Color(0xFF3B3B3B),
    navBorder = Color(0xFF2D2D2D),
    navSelected = Color(0xFF2C2C2C),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFC5C5C5),
    textTertiary = Color(0xFF7D7D7D),
    divider = Color(0xFF3B3B3B),
    brand = Color(0xFF2563EB),
    onBrand = Color(0xFFFFFFFF),
    scrim = Color(0xB3000000),
    surfaceHigh = Color(0xFF2C2C2C),
    border = Color(0xFF2D2D2D),
    danger = Color(0xFFDC2626),
)

val LightFilesColors = FilesColors(
    isDark = false,
    bgApp = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    tile = Color(0xFFFFFFFF),
    tileGlow = Color(0x1A2563EB),
    chip = Color(0xFFFFFFFF),
    iconChip = Color(0xFFE6E8EC),
    navBorder = Color(0xFFE1E3E8),
    navSelected = Color(0xFFE8EAEE),
    textPrimary = Color(0xFF0B0B0C),
    textSecondary = Color(0xFF4B4F56),
    textTertiary = Color(0xFF6B7078),
    divider = Color(0xFFD9DCE1),
    brand = Color(0xFF2563EB),
    onBrand = Color(0xFFFFFFFF),
    scrim = Color(0x99000000),
    surfaceHigh = Color(0xFFE8EAEE),
    border = Color(0xFFE1E3E8),
    danger = Color(0xFFDC2626),
)
