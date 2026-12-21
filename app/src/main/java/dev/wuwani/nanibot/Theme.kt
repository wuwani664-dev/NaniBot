package dev.wuwani.nanibot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// "Neon Purgatory" palette, same as the AutoFarmers GUI
val Accent = Color(0xFF22E3FF)      // cyan
val OnAccent = Color(0xFF04121A)    // text on a bright fill
val AccentSoft = Color(0xFF0B2A36)
val Magenta = Color(0xFFFF3FA4)     // highlights only, never a button
val MagentaSoft = Color(0xFF240D1F)
val MagentaText = Color(0xFFFF8CC8)
val Good = Color(0xFF39FF9E)
val Warn = Color(0xFFF5E663)
val Bad = Color(0xFFFF3B5C)
val Bg = Color(0xFF06070C)
val GridLine = Color(0xFF0D1420)
val Surface1 = Color(0xFF08101A)
val Surface2 = Color(0xFF0F1C2A)
val Line = Color(0xFF16324A)
val LineBright = Color(0xFF1F4A66)
val LineControl = Color(0xFF3F7698)  // outline of anything you can press or type in (3:1 on every background)
val Ink = Color(0xFFD9E6F2)
val Muted = Color(0xFF7F9BB3)

/** Square corners everywhere; [Angled] is the cut corner of the big neon buttons. */
val Sharp = RoundedCornerShape(0.dp)
val Angled = CutCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomEnd = 16.dp, bottomStart = 0.dp)
val PanelBorder = BorderStroke(1.dp, Line)

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Headings */
val Orbitron = FontFamily(variable(R.font.orbitron, 600), variable(R.font.orbitron, 800))
/** UI text */
val Rajdhani = FontFamily(
    Font(R.font.rajdhani_medium, FontWeight.Medium),
    Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
    Font(R.font.rajdhani_bold, FontWeight.Bold),
)
/** Logs and command output */
val Mono = FontFamily(variable(R.font.jetbrains_mono, 400), variable(R.font.jetbrains_mono, 600))

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentSoft,
    onPrimaryContainer = Accent,
    secondary = Accent,
    onSecondary = OnAccent,
    secondaryContainer = AccentSoft,
    onSecondaryContainer = Accent,
    tertiary = Magenta,
    onTertiary = OnAccent,
    tertiaryContainer = MagentaSoft,
    onTertiaryContainer = MagentaText,
    background = Bg,
    onBackground = Ink,
    surface = Bg,
    onSurface = Ink,
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    surfaceTint = Accent,
    surfaceContainerLowest = Bg,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface2,
    outline = LineControl,
    outlineVariant = Line,
    error = Bad,
    onError = OnAccent,
)

private val shapes = Shapes(extraSmall = Sharp, small = Sharp, medium = Sharp, large = Sharp, extraLarge = Sharp)

private val typography = Typography().run {
    fun TextStyle.head() = copy(fontFamily = Orbitron, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    fun TextStyle.ui(w: FontWeight = FontWeight.Medium) = copy(fontFamily = Rajdhani, fontWeight = w)
    copy(
        displayLarge = displayLarge.head(), displayMedium = displayMedium.head(), displaySmall = displaySmall.head(),
        headlineLarge = headlineLarge.head(), headlineMedium = headlineMedium.head(),
        headlineSmall = headlineSmall.head().copy(fontSize = 18.sp),  // dialog titles
        titleLarge = titleLarge.head(), titleMedium = titleMedium.ui(FontWeight.Bold), titleSmall = titleSmall.ui(FontWeight.Bold),
        bodyLarge = bodyLarge.ui().copy(fontSize = 17.sp, letterSpacing = 0.2.sp),
        bodyMedium = bodyMedium.ui().copy(fontSize = 16.sp, letterSpacing = 0.2.sp),
        bodySmall = bodySmall.ui().copy(fontSize = 14.sp),
        labelLarge = labelLarge.ui(FontWeight.Bold).copy(fontSize = 15.sp, letterSpacing = 0.8.sp),
        labelMedium = labelMedium.ui(FontWeight.SemiBold).copy(fontSize = 13.sp),
        labelSmall = labelSmall.ui(FontWeight.SemiBold).copy(fontSize = 12.sp),
    )
}

@Composable
fun NaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
}
