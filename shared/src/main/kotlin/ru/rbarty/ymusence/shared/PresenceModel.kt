package ru.rbarty.ymusence.shared

import java.net.URI

/**
 * Platform-neutral media snapshot. Platform adapters convert native media
 * metadata into this model before the shared presence mapper is called.
 */
data class PresenceTrack(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val sourceAppName: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val mediaUrl: String? = null
)

data class PresencePayload(
    val details: String,
    val state: String,
    val sourceAppName: String,
    val startTimestampSeconds: Long?,
    val endTimestampSeconds: Long?,
    val artworkUrl: String?,
    val buttonUrl: String?
)

/**
 * The single source of truth for track-to-Discord mapping on Android,
 * Windows and Linux.
 */
object PresenceMapper {
    private const val PLACEHOLDER_ARTWORK_URL =
        "https://raw.githubusercontent.com/RbxArty/R.MusEnce/diagnostics/discord-callback-telemetry/assets/rmusence-music-placeholder.png"
    private const val ALL_RELEASES_URL = "https://github.com/RbxArty/R.MusEnce/releases"

    fun fromTrack(track: PresenceTrack, nowEpochSeconds: Long): PresencePayload? {
        val title = track.title.trim()
        if (title.isEmpty()) return null

        val artist = track.artist.trim()
        val duration = track.durationMs.coerceAtLeast(0L)
        val position = track.positionMs.coerceAtLeast(0L).let {
            if (duration > 0L) it.coerceAtMost(duration) else it
        }
        val timestamps = if (track.isPlaying && duration > 0L) {
            val elapsedSeconds = position / 1_000L
            val remainingSeconds = ((duration - position).coerceAtLeast(0L)) / 1_000L
            saturatingSubtract(nowEpochSeconds, elapsedSeconds).coerceAtLeast(0L) to
                saturatingAdd(nowEpochSeconds, remainingSeconds).coerceAtLeast(0L)
        } else null

        return PresencePayload(
            details = title.take(128),
            state = when {
                track.isBuffering -> listOf("Buffering", artist).filter(String::isNotBlank).joinToString(" • ").take(128)
                track.isPlaying -> artist.take(128)
                else -> listOf("Paused", artist).filter(String::isNotBlank).joinToString(" • ").take(128)
            },
            sourceAppName = track.sourceAppName.trim().ifBlank { track.packageName }.take(128),
            startTimestampSeconds = timestamps?.first,
            endTimestampSeconds = timestamps?.second,
            // Discord displays the application icon when large_image is omitted.
            // Use the same branded music placeholder as the app UI when no cover was found.
            artworkUrl = track.artworkUrl?.let(::validatedHttpsUrl) ?: PLACEHOLDER_ARTWORK_URL,
            // Built-in playback links to R.MusEnce releases; external sources retain their own URLs.
            buttonUrl = when (track.packageName.lowercase()) {
                "ru.rbarty.ymusence", "ru.rbarty.ymusence.debug", "ru.rbarty.ymusence.release" -> ALL_RELEASES_URL
                else -> track.mediaUrl?.let(::validatedHttpsUrl) ?: serviceLandingPage(track.packageName)
            }
        )
    }

    private fun validatedHttpsUrl(value: String): String? = runCatching {
        val candidate = value.trim()
        val uri = URI(candidate)
        candidate.takeIf {
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && candidate.length <= 2048
        }
    }.getOrNull()

    private fun serviceLandingPage(packageName: String): String? = when (packageName.lowercase()) {
        "com.spotify.music" -> "https://open.spotify.com/"
        "ru.yandex.music", "ru.yandex.music.debug" -> "https://music.yandex.ru/"
        "com.google.android.apps.youtube.music" -> "https://music.youtube.com/"
        "com.apple.android.music" -> "https://music.apple.com/"
        "com.soundcloud.android" -> "https://soundcloud.com/"
        "deezer.android.app" -> "https://www.deezer.com/"
        "com.vkontakte.android" -> "https://vk.com/music"
        "com.bandcamp.android" -> "https://bandcamp.com/"
        "com.amazon.mp3" -> "https://music.amazon.com/"
        else -> null
    }

    private fun saturatingAdd(left: Long, right: Long): Long =
        if (right > 0L && left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right

    private fun saturatingSubtract(left: Long, right: Long): Long =
        if (right > 0L && left < Long.MIN_VALUE + right) Long.MIN_VALUE else left - right
}
