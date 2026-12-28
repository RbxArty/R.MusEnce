package ru.rbarty.ymusence.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ru.rbarty.ymusence.R

private fun variableFont(resource: Int) = FontFamily(
    Font(resource, FontWeight.Thin),
    Font(resource, FontWeight.ExtraLight),
    Font(resource, FontWeight.Light),
    Font(resource, FontWeight.Normal),
    Font(resource, FontWeight.Medium),
    Font(resource, FontWeight.SemiBold),
    Font(resource, FontWeight.Bold),
    Font(resource, FontWeight.ExtraBold),
    Font(resource, FontWeight.Black)
)

private val InterFamily = variableFont(R.font.inter)
private val ManropeFamily = variableFont(R.font.manrope)
private val RubikFamily = variableFont(R.font.rubik)
private val OnestFamily = variableFont(R.font.onest)
private val NunitoFamily = variableFont(R.font.nunito)
private val SpaceGroteskFamily = variableFont(R.font.space_grotesk)

internal fun appFontFamily(id: String): FontFamily = when (id) {
    "manrope" -> ManropeFamily
    "rubik" -> RubikFamily
    "onest" -> OnestFamily
    "nunito" -> NunitoFamily
    "space_grotesk" -> SpaceGroteskFamily
    else -> InterFamily
}
