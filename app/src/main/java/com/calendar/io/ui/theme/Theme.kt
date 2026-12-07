package com.calendar.io.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IndigoPrimary = Color(0xFF6366F1)
val TealAccent = Color(0xFF14B8A6)
val EmeraldPrimary = Color(0xFF6366F1) // Đồng bộ tông tím-xanh chủ đạo mới
val AmberAccent = Color(0xFFF59E0B)
val DangerRed = Color(0xFFEF4444)
val SoftBg = Color(0xFFF6F8FC)

private val AppColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    secondary = TealAccent,
    background = SoftBg,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A)
)

@Composable
fun LichNganSachTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
