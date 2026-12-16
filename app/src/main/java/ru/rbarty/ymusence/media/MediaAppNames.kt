package ru.rbarty.ymusence.media

/**
 * Converts Android package identifiers and resolved application labels into
 * stable, human-readable names used by Rich Presence and listening statistics.
 */
object MediaAppNames {
    fun displayName(packageName: String, resolvedName: String = ""): String =
        when (packageName.lowercase()) {
            "ru.yandex.music" -> "Яндекс Музыка"
            else -> resolvedName.takeIf { it.isNotBlank() } ?: packageName.ifBlank { "Unknown" }
        }
}
