package ru.rbarty.ymusence.presence

import android.app.Activity
import android.content.SharedPreferences
import android.util.Log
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
    // A previous app process may have died without sending ClearRichPresence.
    // Clear that stale session once after this process reconnects to Discord.
    private var stalePresenceClearedForProcess = false

    @Synchronized
    fun initialize(activity: Activity, prefs: SharedPreferences): Boolean {
        musicEnabled = prefs.getBoolean("discordPresenceEnabled", false)
        prefs.edit().remove("videoPresenceEnabled").apply()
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
        if (track == null || !musicEnabled) {
            current.clear()
            return
        }
        val now = System.currentTimeMillis() / 1_000L
        val payload = DiscordPresenceMapper.fromTrack(track, now) ?: run {
            current.clear()
            return
        }
        Log.i("YMusenceDiscord", "Publishing track from package=${track.packageName}; buttonAvailable=${payload.buttonUrl != null}; source=${payload.sourceAppName}")
        current.publish(
            payload.details,
            payload.state,
            payload.sourceAppName,
            payload.startTimestampSeconds,
            payload.endTimestampSeconds,
            payload.artworkUrl,
            payload.album,
            payload.buttonUrl
        )
    }

    fun lastError(): String? = bridge?.lastError
}
