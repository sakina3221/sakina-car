package com.sakina.car.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

data class Palette(
    val nameAr: String,
    val bg: Color,
    val bgGlow: Color,
    val panel: Color,
    val panelAlt: Color,
    val border: Color,
    val text: Color,
    val textDim: Color,
    val accent: Color,
    val accent2: Color,
    val good: Color = Color(0xFF3DDC84),
    val warn: Color = Color(0xFFFFB020),
    val bad: Color = Color(0xFFFF4D5A)
)

/** The 5 theme styles. */
val Themes = listOf(
    // 1 - منتصف الليل: the look from the mockup (deep navy + blue)
    Palette("منتصف الليل", Color(0xFF0B0E14), Color(0xFF14223F), Color(0xFF10141C), Color(0xFF181D28),
        Color(0xFF262C3A), Color(0xFFF2F5FA), Color(0xFF8A93A6), Color(0xFF4C8DFF), Color(0xFF7AB0FF)),
    // 2 - الزمرد: green
    Palette("الزمرد", Color(0xFF080F0D), Color(0xFF0E3A2E), Color(0xFF0E1714), Color(0xFF15211D),
        Color(0xFF22352E), Color(0xFFEFF8F4), Color(0xFF7FA595), Color(0xFF22D3A0), Color(0xFF7CF0CB)),
    // 3 - القرمزي: sport red
    Palette("القرمزي", Color(0xFF0E0809), Color(0xFF3A0F16), Color(0xFF160E10), Color(0xFF211418),
        Color(0xFF3A2227), Color(0xFFFBF0F1), Color(0xFFA98B90), Color(0xFFFF3B4E), Color(0xFFFF8A96)),
    // 4 - الذهبي: warm gold
    Palette("الذهبي", Color(0xFF0D0B07), Color(0xFF3A2C0A), Color(0xFF16130C), Color(0xFF211C12),
        Color(0xFF3A3220), Color(0xFFFBF6EA), Color(0xFFA99C7E), Color(0xFFF5B83D), Color(0xFFFFD97F)),
    // 5 - النيون: violet / neon
    Palette("النيون", Color(0xFF09060F), Color(0xFF2A1252), Color(0xFF120D1C), Color(0xFF1B1428),
        Color(0xFF2F2447), Color(0xFFF6F0FF), Color(0xFF9C8DBA), Color(0xFFB36CFF), Color(0xFF38E8FF))
)

val LocalPalette = compositionLocalOf { Themes[0] }
