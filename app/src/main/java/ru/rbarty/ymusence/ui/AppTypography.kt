package ru.rbarty.ymusence.ui

import androidx.compose.material3.Typography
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
private val IbmPlexSansFamily = variableFont(R.font.ibm_plex_sans)
private val SpaceGroteskFamily = variableFont(R.font.space_grotesk)

internal fun appFontFamily(id: String): FontFamily = when (id) {
    "manrope" -> ManropeFamily
    "rubik" -> RubikFamily
    "onest" -> OnestFamily
    "nunito" -> NunitoFamily
    "ibm_plex_sans" -> IbmPlexSansFamily
    "space_grotesk" -> SpaceGroteskFamily
    else -> InterFamily
}

private val BaseAppTypography = Typography()

internal fun appTypography(fontFamily: FontFamily): Typography = BaseAppTypography.copy(
    displayLarge = BaseAppTypography.displayLarge.copy(fontFamily = fontFamily),
    displayMedium = BaseAppTypography.displayMedium.copy(fontFamily = fontFamily),
    displaySmall = BaseAppTypography.displaySmall.copy(fontFamily = fontFamily),
    headlineLarge = BaseAppTypography.headlineLarge.copy(fontFamily = fontFamily),
    headlineMedium = BaseAppTypography.headlineMedium.copy(fontFamily = fontFamily),
    headlineSmall = BaseAppTypography.headlineSmall.copy(fontFamily = fontFamily),
    titleLarge = BaseAppTypography.titleLarge.copy(fontFamily = fontFamily),
    titleMedium = BaseAppTypography.titleMedium.copy(fontFamily = fontFamily),
    titleSmall = BaseAppTypography.titleSmall.copy(fontFamily = fontFamily),
    bodyLarge = BaseAppTypography.bodyLarge.copy(fontFamily = fontFamily),
    bodyMedium = BaseAppTypography.bodyMedium.copy(fontFamily = fontFamily),
    bodySmall = BaseAppTypography.bodySmall.copy(fontFamily = fontFamily),
    labelLarge = BaseAppTypography.labelLarge.copy(fontFamily = fontFamily),
    labelMedium = BaseAppTypography.labelMedium.copy(fontFamily = fontFamily),
    labelSmall = BaseAppTypography.labelSmall.copy(fontFamily = fontFamily)
)
