package ru.rbarty.ymusence.presence

import android.app.Activity
import android.content.SharedPreferences
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.media.MusicTrack

/**
 * Process-wide Rich Presence owner. The notification-listener service can update
 * this runtime while the Compose activity is in the background.
 */
object DiscordPresenceRuntime {
    private var bridge: DiscordSocialSdkBridge? = null
    private var preferences: SharedPreferences? = null
    @Volatile private var enabled: Boolean = false

    @Synchronized
    fun initialize(activity: Activity, prefs: SharedPreferences): Boolean {
        preferences = prefs
        enabled = prefs.getBoolean("discordPresenceEnabled", false)
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) return false
        val current = bridge ?: DiscordSocialSdkBridge(activity).also { bridge = it }
        return current.initialize()
    }

    fun setEnabled(value: Boolean, prefs: SharedPreferences) {
        preferences = prefs
        enabled = value
        prefs.edit().putBoolean("discordPresenceEnabled", value).apply()
        if (!value) bridge?.clear()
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
