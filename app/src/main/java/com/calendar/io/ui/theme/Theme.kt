package com.calendar.io.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

val FacebookBlue = Color(0xFF1877F2)
val FacebookDividerLight = Color(0xFFE4E6EB)
val FacebookDividerDark = Color(0xFF18191A)

val IndigoPrimary = Color(0xFF1877F2)
val TealAccent = Color(0xFF14B8A6)
val EmeraldPrimary = Color(0xFF1877F2)
val AmberAccent = Color(0xFFF59E0B)
val DangerRed = Color(0xFFEF4444)
val SoftBg = Color(0xFFF0F2F5)
val DarkSoftBg = Color(0xFF18191A)
val DarkSurfaceCard = Color(0xFF242526)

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
    primary = FacebookBlue,
    secondary = TealAccent,
    background = SoftBg,
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF050505),
    onSurface = Color(0xFF050505)
)

private val AppDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4599FF),
    secondary = TealAccent,
    background = DarkSoftBg,
    surface = DarkSurfaceCard,
    onPrimary = Color.White,
    onBackground = Color(0xFFE4E6EB),
    onSurface = Color(0xFFE4E6EB)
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
