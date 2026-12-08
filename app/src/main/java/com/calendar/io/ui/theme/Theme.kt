package com.calendar.io.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

val IndigoPrimary = Color(0xFF6366F1)
val TealAccent = Color(0xFF14B8A6)
val EmeraldPrimary = Color(0xFF6366F1) // Đồng bộ tông tím-xanh chủ đạo mới
val AmberAccent = Color(0xFFF59E0B)
val DangerRed = Color(0xFFEF4444)
val SoftBg = Color(0xFFF6F8FC)
val DarkSoftBg = Color(0xFF0F172A)
val DarkSurfaceCard = Color(0xFF1E293B)

object ThemeModeManager {
    private const val PREF_NAME = "chat_online_theme_prefs"
    private const val KEY_DARK = "is_dark_mode"

    val isDarkTheme = mutableStateOf(false)

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        isDarkTheme.value = prefs.getBoolean(KEY_DARK, false)
    }

    fun toggle(context: Context) {
        setDark(context, !isDarkTheme.value)
    }

    fun setDark(context: Context, enabled: Boolean) {
        isDarkTheme.value = enabled
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK, enabled)
            .apply()
    }
}

private val AppColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    secondary = TealAccent,
    background = SoftBg,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A)
)

private val AppDarkColorScheme = darkColorScheme(
    primary = Color(0xFF818CF8),
    secondary = TealAccent,
    background = DarkSoftBg,
    surface = DarkSurfaceCard,
    onPrimary = Color.White,
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF1F5F9)
)

@Composable
fun LichNganSachTheme(
    darkTheme: Boolean = ThemeModeManager.isDarkTheme.value,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AppDarkColorScheme else AppColorScheme,
        content = content
    )
}
