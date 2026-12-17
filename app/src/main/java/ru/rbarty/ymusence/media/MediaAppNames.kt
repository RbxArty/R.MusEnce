package ru.rbarty.ymusence.media

/**
 * Resolves Android package IDs and saved display labels to one canonical app name.
 * The same result is used in Discord Rich Presence and listening statistics.
 */
object MediaAppNames {
    fun displayName(packageName: String, resolvedName: String = ""): String {
        val packageId = packageName.trim().lowercase()
        val label = resolvedName.trim()
        val normalizedLabel = label.lowercase()

        if (packageId == "ru.yandex.music" ||
            normalizedLabel in setOf("ru.yandex.music", "яндекс музыка", "yandex music", "yandex музыка")
        ) return "Яндекс Музыка"

        return label.takeIf { it.isNotBlank() && it != packageName }
            ?: packageName.trim().takeIf { it.isNotBlank() }
            ?: "Unknown"
    }
}
