package dev.wuwani.nanibot

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF8B6CFF)
val AccentSoft = Color(0xFF2A2342)
val Good = Color(0xFF3DDC84)
val Warn = Color(0xFFFFB547)
val Bad = Color(0xFFFF5C6C)
val Bg = Color(0xFF0B0C10)
val Surface1 = Color(0xFF14161C)
val Surface2 = Color(0xFF1C1F27)
val Muted = Color(0xFF8C90A0)

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = AccentSoft,
    onPrimaryContainer = Color(0xFFE3DBFF),
    secondary = Color(0xFF6EE7F0),
    background = Bg,
    onBackground = Color(0xFFECECF1),
    surface = Bg,
    onSurface = Color(0xFFECECF1),
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerLow = Surface1,
    outline = Color(0xFF30333D),
    error = Bad,
)

@Composable
fun NaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
