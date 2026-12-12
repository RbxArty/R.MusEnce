package ru.rbarty.ymusence.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val YMusenceColors = darkColorScheme(
    primary = Color(0xFFB69AFF),
    secondary = Color(0xFFD16BE8),
    background = Color(0xFF090711),
    surface = Color(0xFF171321),
    onPrimary = Color(0xFF21143D),
    onBackground = Color(0xFFF7F2FF),
    onSurface = Color(0xFFF7F2FF)
)

@Composable
fun YMusenceTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = YMusenceColors, content = content)
}
