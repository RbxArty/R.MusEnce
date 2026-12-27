package ru.rbarty.ymusence.media

/** Removes download-site labels accidentally exposed as track metadata by some players. */
internal object TrackMetadataSanitizer {
    private val domainPattern = Regex(
        "(?i)^(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:/.*)?$"
    )
    private val trailingSourceTag = Regex(
        "(?i)\\s*[\\[(]\\s*(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}\\s*[\\])]\\s*$"
    )
    private val trailingBareDomain = Regex(
        "(?i)\\s*(?:[-|–—•]\\s*)?(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}/?\\s*$"
    )

    fun cleanTitle(value: String): String = value
        .replace(trailingSourceTag, "")
        .replace(trailingBareDomain, "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun cleanArtist(value: String): String {
        val cleaned = cleanTitle(value)
        return if (cleaned.isBlank() || domainPattern.matches(cleaned)) "" else cleaned
    }

    fun cleanOptional(value: String): String = cleanTitle(value)
        .takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
        .orEmpty()
}
