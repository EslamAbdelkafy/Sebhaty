package com.tasbeeh.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tasbeeh.app.data.preferences.ThemeMode

val EmeraldPrimary = Color(0xFF0D4A38)
val EmeraldSecondary = Color(0xFF196B52)
val EmeraldLuminous = Color(0xFF288B6B)
val GoldAccent = Color(0xFFC89D28)
val GoldBright = Color(0xFFE3C05B)
val CreamBackground = Color(0xFFF7F3EA)
val CreamSurface = Color(0xFFFFFDF8)
val CreamSurfaceVariant = Color(0xFFEDE6D7)
val DarkBackground = Color(0xFF08110E)
val DarkSurface = Color(0xFF101E19)
val DarkSurfaceVariant = Color(0xFF192D26)

@Immutable
data class SebhatyExtendedColors(
    val isDark: Boolean,
    val gold: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val dialGlow: Color,
    val dialInnerSurface: Color,
    val progressStart: Color,
    val progressEnd: Color,
    val success: Color,
    val successContainer: Color
)

private val LightExtendedColors = SebhatyExtendedColors(
    isDark = false,
    gold = Color(0xFFC59922),
    goldContainer = Color(0xFFFAF0D1),
    onGoldContainer = Color(0xFF574000),
    cardSurface = Color(0xFFFFFDF8),
    cardBorder = Color(0xFFE6DEC9),
    subtleSurface = Color(0xFFF1EBDD),
    heroStart = Color(0xFF0D4A38),
    heroEnd = Color(0xFF17664F),
    dialGlow = Color(0xFF1D7A5E),
    dialInnerSurface = Color(0xFFFFFEFA),
    progressStart = Color(0xFF0D4A38),
    progressEnd = Color(0xFF2D9B78),
    success = Color(0xFF1B7A4B),
    successContainer = Color(0xFFDDF3E6)
)

private val DarkExtendedColors = SebhatyExtendedColors(
    isDark = true,
    gold = Color(0xFFE4C25E),
    goldContainer = Color(0xFF3A3012),
    onGoldContainer = Color(0xFFF8E6A8),
    cardSurface = Color(0xFF101E19),
    cardBorder = Color(0xFF213A31),
    subtleSurface = Color(0xFF172B24),
    heroStart = Color(0xFF0F3E30),
    heroEnd = Color(0xFF195946),
    dialGlow = Color(0xFF4CC69C),
    dialInnerSurface = Color(0xFF0E1B16),
    progressStart = Color(0xFF3AA983),
    progressEnd = Color(0xFF7BE2BD),
    success = Color(0xFF5DD39E),
    successContainer = Color(0xFF133628)
)

val LocalSebhatyColors = staticCompositionLocalOf { LightExtendedColors }

object SebhatyDesign {
    val colors: SebhatyExtendedColors
        @Composable
        get() = LocalSebhatyColors.current
}

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EFE5),
    onPrimaryContainer = Color(0xFF062A1F),
    secondary = GoldAccent,
    onSecondary = Color(0xFF2A2000),
    secondaryContainer = Color(0xFFF7ECC9),
    onSecondaryContainer = Color(0xFF3D2D00),
    background = CreamBackground,
    onBackground = Color(0xFF14211D),
    surface = CreamSurface,
    onSurface = Color(0xFF14211D),
    surfaceVariant = CreamSurfaceVariant,
    onSurfaceVariant = Color(0xFF52635D),
    outline = Color(0xFF9EB0A8),
    outlineVariant = Color(0xFFE4DCCB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF63CCA7),
    onPrimary = Color(0xFF03281C),
    primaryContainer = Color(0xFF114736),
    onPrimaryContainer = Color(0xFFD4F5E8),
    secondary = GoldBright,
    onSecondary = Color(0xFF281E00),
    secondaryContainer = Color(0xFF423511),
    onSecondaryContainer = Color(0xFFF8E8B5),
    background = DarkBackground,
    onBackground = Color(0xFFECF3F0),
    surface = DarkSurface,
    onSurface = Color(0xFFECF3F0),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFA2B8AF),
    outline = Color(0xFF486158),
    outlineVariant = Color(0xFF20372F)
)

private val SebhatyTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    )
)

private val SebhatyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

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

    val view = LocalView.current
    val context = LocalContext.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val colorScheme = if (isDark) DarkColors else LightColors
    val extendedColors = if (isDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalSebhatyColors provides extendedColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SebhatyTypography,
            shapes = SebhatyShapes,
            content = content
        )
    }
}
