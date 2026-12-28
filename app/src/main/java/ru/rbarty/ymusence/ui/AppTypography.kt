package ru.rbarty.ymusence.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import ru.rbarty.ymusence.R

private fun variableFont(resource: Int, weights: IntRange) = FontFamily(
    *weights.step(100).map { weight ->
        Font(
            resource,
            FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight))
        )
    }.toTypedArray()
)

private val InterFamily = variableFont(R.font.inter, 100..900)
private val ManropeFamily = variableFont(R.font.manrope, 200..800)
private val RubikFamily = variableFont(R.font.rubik, 300..900)
private val OnestFamily = variableFont(R.font.onest, 100..900)
private val NunitoFamily = variableFont(R.font.nunito, 200..1000)
private val IbmPlexSansFamily = variableFont(R.font.ibm_plex_sans, 100..700)

private val ModernFamily = variableFont(R.font.golos_text, 400..900)
private val TempoFamily = variableFont(R.font.oswald, 200..700)
private val SakuraFamily = variableFont(R.font.comfortaa, 300..700)
private val YandexMusicFamily = variableFont(R.font.unbounded, 200..900)
private val JournalFamily = variableFont(R.font.caveat, 400..700)
private val MainframeFamily = variableFont(R.font.jetbrains_mono, 100..800)
private val JellybeanFamily = NunitoFamily
private val EightBitFamily = FontFamily(Font(R.font.press_start_2p, FontWeight.Normal))
private val HeadbangFamily = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
private val SerifFamily = FontFamily(Font(R.font.yeseva_one, FontWeight.Normal))

internal fun appFontFamily(id: String): FontFamily = when (id) {
    // Current style presets.
    "modern", "golos_text" -> ModernFamily
    "tempo", "oswald" -> TempoFamily
    "sakura", "comfortaa" -> SakuraFamily
    "jellybean" -> JellybeanFamily
    "8bit", "press_start_2p" -> EightBitFamily
    "mainframe", "jetbrains_mono", "monospace" -> MainframeFamily
    "journal", "caveat" -> JournalFamily
    "headbang", "russo_one" -> HeadbangFamily
    "yandex_music", "unbounded" -> YandexMusicFamily
    "serif", "yeseva_one" -> SerifFamily

    // Legacy IDs remain readable for already-saved preferences.
    "manrope" -> ManropeFamily
    "rubik" -> RubikFamily
    "onest" -> OnestFamily
    "nunito" -> NunitoFamily
    "ibm_plex_sans" -> IbmPlexSansFamily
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
