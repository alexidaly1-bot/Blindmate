package au.ridefare.app.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import au.ridefare.app.R
import au.ridefare.app.data.ThemeMode

/** The shared colour palette. Widgets use the same values (see widget/WidgetColors.kt). */
data class Pal(
    val dark: Boolean,
    val bg: Color,            // pale warm / near-black page background
    val header: Color,        // teal / deep green header
    val onHeader: Color,
    val field: Color,         // soft sage / dark slate input cards
    val fieldBorder: Color,
    val text: Color,          // deep navy / near-white
    val sub: Color,           // secondary text
    val button: Color,        // deep navy (light) / mint (dark)
    val onButton: Color,
    val mint: Color,
    val uberBg: Color, val uberBorder: Color, val uberChip: Color, val onUberChip: Color, val uberAccent: Color,
    val didiBg: Color, val didiBorder: Color, val didiChip: Color, val onDidiChip: Color, val didiAccent: Color,
    val infoBg: Color, val infoText: Color, val lavender: Color,
    val nav: Color, val navSel: Color, val navUnsel: Color, val navSettings: Color,
    val warn: Color,
)

val LightPal = Pal(
    dark = false,
    bg = Color(0xFFFBF5F7), header = Color(0xFF2DB28A), onHeader = Color(0xFFFFFFFF),
    field = Color(0xFFCDEBDD), fieldBorder = Color(0xFFB5DCCB),
    text = Color(0xFF17174A), sub = Color(0xFF4E5078),
    button = Color(0xFF17174A), onButton = Color(0xFFFFFFFF), mint = Color(0xFF7FE0C0),
    uberBg = Color(0xFFCDEBDD), uberBorder = Color(0xFFB5DCCB), uberChip = Color(0xFF8EE3C7), onUberChip = Color(0xFF17174A), uberAccent = Color(0xFF17174A),
    didiBg = Color(0xFFFFC9DE), didiBorder = Color(0xFFF5B4CE), didiChip = Color(0xFFFF8FBC), onDidiChip = Color(0xFF17174A), didiAccent = Color(0xFF17174A),
    infoBg = Color(0xFFE2D9F5), infoText = Color(0xFF17174A), lavender = Color(0xFFB9A8E8),
    nav = Color(0xFF17174A), navSel = Color(0xFF7FE0C0), navUnsel = Color(0xFFC9B8F5), navSettings = Color(0xFFFF8FBC),
    warn = Color(0xFFB3261E),
)

val DarkPal = Pal(
    dark = true,
    bg = Color(0xFF0E1020), header = Color(0xFF1B5E52), onHeader = Color(0xFFFFFFFF),
    field = Color(0xFF1B2033), fieldBorder = Color(0xFF343A52),
    text = Color(0xFFF2F2FA), sub = Color(0xFFB4B8D4),
    button = Color(0xFF7FE0C0), onButton = Color(0xFF0E1020), mint = Color(0xFF7FE0C0),
    uberBg = Color(0xFF14403F), uberBorder = Color(0xFF2E8A72), uberChip = Color(0xFF7FE0C0), onUberChip = Color(0xFF0E1020), uberAccent = Color(0xFF7FE0C0),
    didiBg = Color(0xFF48283F), didiBorder = Color(0xFFE58AB0), didiChip = Color(0xFFFFB3D1), onDidiChip = Color(0xFF0E1020), didiAccent = Color(0xFFFF9EC4),
    infoBg = Color(0xFF352F66), infoText = Color(0xFFEDE7FF), lavender = Color(0xFFC9B8F5),
    nav = Color(0xFF171A2C), navSel = Color(0xFF7FE0C0), navUnsel = Color(0xFFC9B8F5), navSettings = Color(0xFFFF9EC4),
    warn = Color(0xFFFFB4AB),
)

val LocalPal = staticCompositionLocalOf { LightPal }

val Lexend = FontFamily(
    Font(R.font.lexend_regular, FontWeight.Normal),
    Font(R.font.lexend_medium, FontWeight.Medium),
    Font(R.font.lexend_semibold, FontWeight.SemiBold),
    Font(R.font.lexend_bold, FontWeight.Bold),
)

/** Dyslexia-friendly: Lexend, left aligned, generous size / line height / letter spacing. */
private fun ts(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Lexend, fontWeight = weight, fontSize = size.sp,
    lineHeight = (size * 1.45f).sp, letterSpacing = 0.3.sp,
)

val AppType = Typography(
    displaySmall = ts(32, FontWeight.Bold),
    headlineMedium = ts(26, FontWeight.SemiBold),
    headlineSmall = ts(23, FontWeight.SemiBold),
    titleLarge = ts(22, FontWeight.SemiBold),
    titleMedium = ts(19, FontWeight.SemiBold),
    titleSmall = ts(17, FontWeight.Medium),
    bodyLarge = ts(18),
    bodyMedium = ts(16),
    bodySmall = ts(14),
    labelLarge = ts(18, FontWeight.SemiBold),
    labelMedium = ts(15, FontWeight.Medium),
    labelSmall = ts(13, FontWeight.Medium),
)

@Composable
fun RideTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val pal = if (dark) DarkPal else LightPal
    val scheme = if (dark) darkColorScheme(
        primary = pal.button, onPrimary = pal.onButton, background = pal.bg, onBackground = pal.text,
        surface = pal.field, onSurface = pal.text, surfaceVariant = pal.fieldBorder, onSurfaceVariant = pal.sub,
        secondaryContainer = pal.infoBg, onSecondaryContainer = pal.infoText, outline = pal.fieldBorder,
        surfaceContainerHigh = pal.field, surfaceContainerHighest = pal.fieldBorder, surfaceContainer = pal.field,
        primaryContainer = pal.uberBg, onPrimaryContainer = pal.text, tertiary = pal.didiAccent,
    ) else lightColorScheme(
        primary = pal.button, onPrimary = pal.onButton, background = pal.bg, onBackground = pal.text,
        surface = pal.bg, onSurface = pal.text, surfaceVariant = pal.field, onSurfaceVariant = pal.sub,
        secondaryContainer = pal.infoBg, onSecondaryContainer = pal.infoText, outline = pal.fieldBorder,
        surfaceContainerHigh = pal.bg, surfaceContainerHighest = pal.field, surfaceContainer = pal.bg,
        primaryContainer = pal.uberBg, onPrimaryContainer = pal.text, tertiary = pal.didiAccent,
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = false   // header is always a strong teal/green
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    CompositionLocalProvider(LocalPal provides pal) {
        MaterialTheme(colorScheme = scheme, typography = AppType, content = content)
    }
}
