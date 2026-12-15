package ru.rbarty.ymusence.presence

import java.net.URI
import ru.rbarty.ymusence.media.MusicTrack

/**
 * Platform-neutral Rich Presence data prepared from the Android media session.
 * The official Discord Social SDK adapter can translate this model into its Activity API.
 */
data class DiscordPresencePayload(
    val details: String,
    val state: String,
    val sourceAppName: String,
    val startTimestampSeconds: Long?,
    val endTimestampSeconds: Long?,
    val artworkUrl: String?,
    val album: String,
    val buttonUrl: String?
)

object DiscordPresenceMapper {
    fun fromTrack(track: MusicTrack, nowEpochSeconds: Long): DiscordPresencePayload? {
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
        } else {
            null
        }

        return DiscordPresencePayload(
            details = title.take(128),
            state = when {
                track.isBuffering -> listOf("Buffering", artist).filter { it.isNotBlank() }.joinToString(" • ").take(128)
                track.isPlaying -> artist.take(128)
                else -> listOf("Paused", artist).filter { it.isNotBlank() }.joinToString(" • ").take(128)
            },
            sourceAppName = track.sourceAppName.trim().ifBlank { track.packageName }.take(128),
            startTimestampSeconds = timestamps?.first,
            endTimestampSeconds = timestamps?.second,
            artworkUrl = track.artworkUrl?.let(::validatedHttpsUrl),
            album = track.album.trim().takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) && !it.equals(artist, ignoreCase = true) }?.take(128).orEmpty(),
            // Prefer a real track URL. If the player does not expose one, use the
            // official web landing page for recognized music services so the
            // Spotify-style button is still available.
            buttonUrl = track.mediaUrl?.let(::validatedHttpsUrl)
                ?: serviceLandingPage(track.packageName)
        )
    }

    private fun validatedHttpsUrl(value: String): String? = runCatching {
        val candidate = value.trim()
        val uri = URI(candidate)
        candidate.takeIf {
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                candidate.length <= 2048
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
