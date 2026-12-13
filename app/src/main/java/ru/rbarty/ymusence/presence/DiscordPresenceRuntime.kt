package ru.rbarty.ymusence.presence

import android.app.Activity
import android.content.SharedPreferences
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.media.MusicTrack
import ru.rbarty.ymusence.media.MusicSessionState

/**
 * Process-wide Rich Presence owner. The notification-listener service can update
 * this runtime while the Compose activity is in the background.
 */
object DiscordPresenceRuntime {
    private var bridge: DiscordSocialSdkBridge? = null
    @Volatile private var musicEnabled: Boolean = false
    @Volatile private var videoEnabled: Boolean = false
    // A previous app process may have died without sending ClearRichPresence.
    // Clear that stale session once after this process reconnects to Discord.
    private var stalePresenceClearedForProcess = false

    @Synchronized
    fun initialize(activity: Activity, prefs: SharedPreferences): Boolean {
        musicEnabled = prefs.getBoolean("discordPresenceEnabled", false)
        videoEnabled = prefs.getBoolean("videoPresenceEnabled", false)
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) return false
        val current = bridge ?: DiscordSocialSdkBridge(activity).also { bridge = it }
        if (!current.initialize()) return false

        if (!stalePresenceClearedForProcess) {
            current.clear()
            stalePresenceClearedForProcess = true
        }
        return true
    }

    @Synchronized
    fun setEnabled(value: Boolean, prefs: SharedPreferences) {
        musicEnabled = value
        prefs.edit().putBoolean("discordPresenceEnabled", value).apply()
        publishCurrentSession()
    }

    @Synchronized
    fun setVideoEnabled(value: Boolean, prefs: SharedPreferences) {
        videoEnabled = value
        prefs.edit().putBoolean("videoPresenceEnabled", value).apply()
        publishCurrentSession()
    }

    fun onTrackChanged(track: MusicTrack?) {
        publishTrack(track)
    }

    @Synchronized
    private fun publishCurrentSession() {
        publishTrack(MusicSessionState.track.value)
    }

    @Synchronized
    private fun publishTrack(track: MusicTrack?) {
        val current = bridge ?: return
        if (track == null || (track.isVideo && !videoEnabled) || (!track.isVideo && !musicEnabled)) {
            current.clear()
            return
        }
        val now = System.currentTimeMillis() / 1_000L
        val payload = if (track.isVideo) {
            val position = track.positionMs.coerceAtLeast(0L)
            val duration = track.durationMs.coerceAtLeast(0L)
            DiscordPresencePayload(
                details = track.title.trim().take(128),
                state = (if (track.isPlaying) track.artist.trim() else
                    listOf("Paused", track.artist.trim()).filter { it.isNotBlank() }.joinToString(" • ")).take(128),
                sourceAppName = track.sourceAppName.trim().ifBlank { track.packageName }.take(128),
                startTimestampSeconds = if (track.isPlaying && duration > 0L) (now - position / 1000L).coerceAtLeast(0L) else null,
                endTimestampSeconds = if (track.isPlaying && duration > 0L) (now + (duration - position).coerceAtLeast(0L) / 1000L) else null,
                artworkUrl = track.artworkUrl?.takeIf { it.startsWith("https://", ignoreCase = true) },
                buttonUrl = track.mediaUrl?.takeIf { it.startsWith("https://", ignoreCase = true) },
                isWatching = true
            )
        } else {
            DiscordPresenceMapper.fromTrack(track, now)
        } ?: run {
            current.clear()
            return
        }
        current.publish(
            payload.details,
            payload.state,
            payload.sourceAppName,
            payload.startTimestampSeconds,
            payload.endTimestampSeconds,
            payload.artworkUrl,
            payload.buttonUrl,
            payload.isWatching
        )
    }

    fun lastError(): String? = bridge?.lastError
}
