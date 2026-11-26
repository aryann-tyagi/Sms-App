package dev.localsms

import android.app.Activity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightPalette = lightColorScheme(
    primary = Color(0xFF6554D9), onPrimary = Color.White,
    primaryContainer = Color(0xFFECE8FF), onPrimaryContainer = Color(0xFF41349B),
    secondary = Color(0xFF40766B), secondaryContainer = Color(0xFFE2F3EC), onSecondaryContainer = Color(0xFF25584F),
    background = Color(0xFFF6F7FB), onBackground = Color(0xFF202331),
    surface = Color.White, onSurface = Color(0xFF202331),
    surfaceContainerLow = Color(0xFFFAFAFD), surfaceContainer = Color(0xFFF0F1F7), surfaceContainerHigh = Color(0xFFEBECF4),
    onSurfaceVariant = Color(0xFF737789), outline = Color(0xFF9699AB), outlineVariant = Color(0xFFE9EAF2),
    error = Color(0xFFB33A4B), errorContainer = Color(0xFFFCE8ED), onErrorContainer = Color(0xFF6C2032)
)
private val DarkPalette = darkColorScheme(
    primary = Color(0xFFBDB1FF), onPrimary = Color(0xFF30245F),
    primaryContainer = Color(0xFF30294F), onPrimaryContainer = Color(0xFFE6DFFF),
    secondary = Color(0xFF9ED6C4), secondaryContainer = Color(0xFF213C35), onSecondaryContainer = Color(0xFFBCE9DC),
    background = Color(0xFF111218), onBackground = Color(0xFFECECF4),
    surface = Color(0xFF1C1D26), onSurface = Color(0xFFECECF4),
    surfaceContainerLow = Color(0xFF171820), surfaceContainer = Color(0xFF242530), surfaceContainerHigh = Color(0xFF2D2E3B),
    onSurfaceVariant = Color(0xFFA3A5B8), outline = Color(0xFF777A8C), outlineVariant = Color(0xFF323442)
)
private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.3).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 15.sp, letterSpacing = 0.6.sp)
)

internal val LocalLightTheme = staticCompositionLocalOf { true }
internal val LocalSelectLightTheme = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable fun LocalTheme(dark: Boolean? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as SmsApp
    // A debug design preview owns its own switch and never changes the real preference.
    var previewLight by remember(dark) { mutableStateOf(dark != true) }
    val light = if (dark == null) app.lightTheme.value else previewLight
    val select: (Boolean) -> Unit = { enabled ->
        if (dark == null) app.selectLightTheme(enabled) else previewLight = enabled
    }
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = light
        }
    }
    CompositionLocalProvider(LocalLightTheme provides light, LocalSelectLightTheme provides select) {
        MaterialTheme(colorScheme = if (light) LightPalette else DarkPalette, typography = AppTypography, content = content)
    }
}
