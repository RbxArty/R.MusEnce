package ru.rbarty.ymusence.presence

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
            state = (if (track.isPlaying) artist else listOf("Paused", artist).filter { it.isNotBlank() }.joinToString(" • ")).take(128),
            sourceAppName = track.sourceAppName.trim().ifBlank { track.packageName }.take(128),
            startTimestampSeconds = timestamps?.first,
            endTimestampSeconds = timestamps?.second,
            artworkUrl = track.artworkUrl?.takeIf { it.startsWith("https://", ignoreCase = true) },
            album = track.album.trim().takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) && !it.equals(artist, ignoreCase = true) }?.take(128).orEmpty(),
            // Only expose a button when the player supplies a real HTTPS URL for this track.
            // Never substitute a service homepage: that would open the app, not this song.
            buttonUrl = track.mediaUrl?.trim()?.takeIf {
                it.startsWith("https://", ignoreCase = true) && it.length > "https://".length
            }
        )
    }

    private fun saturatingAdd(left: Long, right: Long): Long =
        if (right > 0L && left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right

    private fun saturatingSubtract(left: Long, right: Long): Long =
        if (right > 0L && left < Long.MIN_VALUE + right) Long.MIN_VALUE else left - right
}
