package com.tasbeeh.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.tasbeeh.app.data.preferences.ThemeMode

val EmeraldPrimary = Color(0xFF0F4C3A)
val EmeraldSecondary = Color(0xFF1A6B52)
val GoldAccent = Color(0xFFD4AF37)
val CreamBackground = Color(0xFFFAF7F0)
val CreamSurface = Color(0xFFF3EDE0)
val DarkBackground = Color(0xFF0B1512)
val DarkSurface = Color(0xFF13221D)
val DarkSurfaceVariant = Color(0xFF1B3029)

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2ECE2),
    onPrimaryContainer = Color(0xFF072B20),
    secondary = GoldAccent,
    onSecondary = Color(0xFF2B2100),
    secondaryContainer = Color(0xFFF5E7B8),
    onSecondaryContainer = Color(0xFF2A2000),
    background = CreamBackground,
    onBackground = Color(0xFF17221E),
    surface = CreamSurface,
    onSurface = Color(0xFF17221E),
    surfaceVariant = Color(0xFFE7DFCE),
    onSurfaceVariant = Color(0xFF475650),
    outline = Color(0xFF9EB0A8)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EC4A0),
    onPrimary = Color(0xFF03291D),
    primaryContainer = Color(0xFF0F4C3A),
    onPrimaryContainer = Color(0xFFCFF3E4),
    secondary = GoldAccent,
    onSecondary = Color(0xFF281E00),
    secondaryContainer = Color(0xFF4D3E10),
    onSecondaryContainer = Color(0xFFF7E7B4),
    background = DarkBackground,
    onBackground = Color(0xFFEAF3EF),
    surface = DarkSurface,
    onSurface = Color(0xFFEAF3EF),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFA9BEB5),
    outline = Color(0xFF4C635B)
)

@Composable
fun SebhatyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColors else LightColors

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
