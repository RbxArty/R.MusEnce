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
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) {
            PresenceDiagnostics.record("Discord Social SDK is not packaged in this build")
            return false
        }
        val current = bridge ?: DiscordSocialSdkBridge(activity).also { bridge = it }
        if (!current.initialize()) {
            PresenceDiagnostics.record("Discord Social SDK initialization failed")
            return false
        }
        PresenceDiagnostics.record("Discord Social SDK initialized; Discord Android package visible=${current.discordAppInstalled}")

        if (!stalePresenceClearedForProcess) {
            current.clear()
            stalePresenceClearedForProcess = true
        }
        return true
    }

    @Synchronized
    fun setEnabled(value: Boolean, prefs: SharedPreferences) {
        musicEnabled = value
        PresenceDiagnostics.record(if (value) "Rich Presence enabled by user" else "Rich Presence disabled by user")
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
    fun testPlayingCompatibility(): Boolean {
        val track = MusicSessionState.track.value
        if (!musicEnabled || track == null || bridge == null) {
            PresenceDiagnostics.record("Playing compatibility test unavailable: presence disabled, no active track, or SDK not initialized")
            return false
        }
        publishTrack(track, forcePlayingActivity = true)
        return true
    }

    @Synchronized
    private fun publishTrack(track: MusicTrack?, forcePlayingActivity: Boolean = false) {
        val current = bridge ?: return
        if (track == null || !musicEnabled) {
            PresenceDiagnostics.record(if (track == null) "Presence cleared: no active media session" else "Presence cleared: feature disabled")
            current.clear()
            return
        }
        val now = System.currentTimeMillis() / 1_000L
        val payload = DiscordPresenceMapper.fromTrack(track, now) ?: run {
            PresenceDiagnostics.record("Presence mapper returned no payload for source package=${track.packageName}")
            current.clear()
            return
        }
        Log.i("YMusenceDiscord", "Publishing track from package=${track.packageName}; buttonAvailable=${payload.buttonUrl != null}; source=${payload.sourceAppName}")
        val buttonHost = payload.buttonUrl?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() } ?: "none"
        // Temporary transport diagnostic: Discord Social SDK documents Playing as the relevant activity type.
        // This branch-only test isolates RPC delivery from Listening activity-type handling.
        val diagnosticForcePlayingActivity = true
        val activityType = if (diagnosticForcePlayingActivity) "Playing (compatibility test)" else "Listening"
        PresenceDiagnostics.record("Publishing presence: type=$activityType; source=${payload.sourceAppName}; package=${track.packageName}; buttonAvailable=${payload.buttonUrl != null}; buttonHost=$buttonHost; playing=${track.isPlaying}")
        val queued = current.publish(
            payload.details,
            payload.state,
            payload.sourceAppName,
            payload.startTimestampSeconds,
            payload.endTimestampSeconds,
            payload.artworkUrl,
            payload.album,
            payload.buttonUrl,
            diagnosticForcePlayingActivity
        )
        PresenceDiagnostics.record(if (queued) "Presence update handed to native Discord SDK bridge" else "Presence update failed before SDK handoff: ${current.lastError ?: "unknown error"}")
    }

    fun lastError(): String? = bridge?.lastError

    @Synchronized
    fun diagnosticsState(): String = buildString {
        append("Baseline runtime v0.2.236")
        append("\\nSDK bridge initialized: ${bridge != null}")
        append("\\nRich Presence enabled: ${musicEnabled}")
        append("\\nDiscord Android package visible: ${bridge?.discordAppInstalled ?: false}")
        append("\\nStale presence cleared this process: ${stalePresenceClearedForProcess}")
    }

    fun lastNativeResult(): String? = bridge?.lastNativePresenceResult()
}