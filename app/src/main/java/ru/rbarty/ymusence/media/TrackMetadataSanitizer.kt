package ru.rbarty.ymusence.media

/** Removes download-site labels accidentally exposed as track metadata by some players. */
internal object TrackMetadataSanitizer {
    private val domainPattern = Regex(
        """(?i)^(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:/.*)?$"""
    )
    // Remove domain labels wherever they occur, not only at the very end.
    // Some downloaders append extra tags after the site name, e.g. "Track [site.net] (HQ)".
    private val domainToken = Regex(
        """(?i)(?<![\\p{L}\\p{N}])(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:/[^\\s]*)?(?![\\p{L}\\p{N}])"""
    )
    private val bracketedDomain = Regex(
        """(?i)[\\[(]\\s*(?:(?:https?://)?(?:www\\.)?)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:/[^]\\)]*)?\\s*[\\])]"""
    )

    fun cleanTitle(value: String): String = value
        .replace(bracketedDomain, " ")
        .replace(domainToken, " ")
        .replace(Regex("""\\s+"""), " ")
        .replace(Regex("""\\s+([,;:])"""), "$1")
        .replace(Regex("""^[\\s\\-–—|•·,;:]+|[\\s\\-–—|•·,;:]+$"""), "")
        .trim()

    fun cleanArtist(value: String): String {
        val cleaned = cleanTitle(value)
        return if (cleaned.isBlank() || domainPattern.matches(cleaned)) "" else cleaned
    }

    fun cleanOptional(value: String): String = cleanTitle(value)
        .takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
        .orEmpty()
}
