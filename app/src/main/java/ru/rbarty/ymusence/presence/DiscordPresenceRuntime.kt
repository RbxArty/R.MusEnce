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
    @Volatile private var enabled: Boolean = false
    // A previous app process may have died without sending ClearRichPresence.
    // Clear that stale session once after this process reconnects to Discord.
    private var stalePresenceClearedForProcess = false

    @Synchronized
    fun initialize(activity: Activity, prefs: SharedPreferences): Boolean {
        enabled = prefs.getBoolean("discordPresenceEnabled", false)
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
        enabled = value
        prefs.edit().putBoolean("discordPresenceEnabled", value).apply()
        if (!value) {
            bridge?.clear()
            return
        }

        // The media listener can already have a current session before the
        // user enables publishing. Replay it immediately instead of waiting
        // for the next metadata/playback callback.
        onTrackChanged(MusicSessionState.track.value)
    }

    fun onTrackChanged(track: MusicTrack?) {
        if (!enabled) return
        val current = bridge ?: return
        if (track == null) {
            current.clear()
            return
        }
        val payload = DiscordPresenceMapper.fromTrack(
            track,
            System.currentTimeMillis() / 1_000L
        ) ?: run {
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
            payload.buttonUrl
        )
    }

    fun lastError(): String? = bridge?.lastError
}
