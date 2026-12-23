package ru.rbarty.ymusence.shared

enum class AppearanceMode { SYSTEM, DARK, LIGHT, AMOLED }
enum class GradientKind { LINEAR, RADIAL, ANGULAR }
enum class ThemeTarget { BACKGROUND, CARD, PANEL, BUTTON, TEXT, ICON }

data class GradientStop(
    val argb: Long,
    val position: Float,
    val opacity: Float = 1f
) {
    init {
        require(argb in 0L..0xFFFFFFFFL)
        require(position in 0f..1f && opacity in 0f..1f)
    }
}

data class ThemeGradient(
    val stops: List<GradientStop>,
    val kind: GradientKind = GradientKind.LINEAR,
    val angle: Float = 45f,
    val animated: Boolean = false,
    val durationMillis: Long = 10000
) {
    init {
        require(stops.size in 2..32)
        require(stops.zipWithNext().all { (a, b) -> a.position <= b.position })
        require(angle.isFinite())
        require(durationMillis in 1000L..120000L)
    }
}

data class AppearanceTheme(
    val id: String,
    val name: String,
    val mode: AppearanceMode = AppearanceMode.DARK,
    val accentArgb: Long = 0xFF9A35FFL,
    val colors: Map<ThemeTarget, Long> = emptyMap(),
    val gradients: Map<ThemeTarget, ThemeGradient> = emptyMap(),
    val cornerRadiusDp: Float = 24f,
    val surfaceOpacity: Float = 1f,
    val blurDp: Float = 0f,
    val glow: Float = 0f,
    val backgroundAssetId: String? = null,
    val schemaVersion: Int = 1
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(accentArgb in 0L..0xFFFFFFFFL)
        require(colors.values.all { it in 0L..0xFFFFFFFFL })
        require(cornerRadiusDp in 0f..64f)
        require(surfaceOpacity in 0f..1f && glow in 0f..1f)
        require(blurDp in 0f..40f)
    }
}

data class AppearancePreferences(
    val mode: AppearanceMode = AppearanceMode.SYSTEM,
    val accentArgb: Long = 0xFF9A35FFL,
    val activeThemeId: String? = null,
    val themes: List<AppearanceTheme> = emptyList(),
    val savedGradients: Map<String, ThemeGradient> = emptyMap()
)
