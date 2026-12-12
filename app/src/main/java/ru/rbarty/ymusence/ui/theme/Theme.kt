package ru.rbarty.ymusence.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val YMusenceColors = darkColorScheme(
    primary = Color(0xFF9A35FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF42136F),
    onPrimaryContainer = Color(0xFFF2DFFF),
    secondary = Color(0xFFE000B8),
    onSecondary = Color.White,
    tertiary = Color(0xFFFF244D),
    onTertiary = Color.White,
    background = Color(0xFF07040F),
    surface = Color(0xFF171024),
    surfaceVariant = Color(0xFF2A1739),
    onBackground = Color(0xFFFFF8FF),
    onSurface = Color(0xFFFFF8FF),
    onSurfaceVariant = Color(0xFFB9A6D0)
)

@Composable
fun YMusenceTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = YMusenceColors, content = content)
}
