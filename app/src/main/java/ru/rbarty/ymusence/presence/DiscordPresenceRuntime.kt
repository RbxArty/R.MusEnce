package ru.rbarty.ymusence.presence

import android.app.Activity
import android.content.SharedPreferences
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.util.Log
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.media.MusicTrack
import ru.rbarty.ymusence.media.MusicSessionState

/**
 * Process-wide Rich Presence owner. The notification-listener service can update
 * this runtime while the Compose activity is in the background.
 *
 * Discord SDK updates are asynchronous. Keep only the newest desired payload,
 * inspect the native callback result, and retry transient failures with backoff.
 */
object DiscordPresenceRuntime {
    private var bridge: DiscordSocialSdkBridge? = null
    @Volatile private var musicEnabled: Boolean = false
    @Volatile private var taskDismissed: Boolean = false
    private var stalePresenceClearedForProcess = false
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var activeNetwork: Network? = null
    private var hasObservedNetwork = false

    private val retryHandler = Handler(Looper.getMainLooper())
    private var desiredPayload: DiscordPresencePayload? = null
    private var desiredForcePlaying = false
    private var inFlightPayload: DiscordPresencePayload? = null
    private var inFlightForcePlaying = false
    private var inFlightRequestId = 0L
    private var inFlightStartedAtMs = 0L
    private var inFlightMinimalTest = false
    private var nextRequestId = 1L
    private var lastSuccessfulPayload: DiscordPresencePayload? = null
    private var lastSuccessfulForcePlaying = false
    private var retryAttempt = 0
    private var resultCheck: Runnable? = null
    private var retryTask: Runnable? = null
    private var heartbeatTask: Runnable? = null
    private var pendingClearTask: Runnable? = null

    @Synchronized
    fun initialize(activity: Activity, prefs: SharedPreferences): Boolean {
        taskDismissed = false
        musicEnabled = prefs.getBoolean("discordPresenceEnabled", false)
        registerNetworkRecovery(activity.applicationContext)
        prefs.edit().remove("videoPresenceEnabled").apply()
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) {
            PresenceDiagnostics.record("Discord Social SDK is not packaged in this build")
            return false
        }
        val discordAppInstalled = runCatching {
            activity.packageManager.getPackageInfo(
                "com.discord",
                android.content.pm.PackageManager.PackageInfoFlags.of(0L)
            )
        }.isSuccess
        PresenceDiagnostics.record(
            if (discordAppInstalled) {
                "Discord Android app is installed and visible to R.MusEnce"
            } else {
                "Discord Android app is not installed or is not visible to Android package queries"
            }
        )
        val current = bridge ?: DiscordSocialSdkBridge(activity).also { bridge = it }
        if (!current.updateActivity(activity) || !current.initialize()) {
            PresenceDiagnostics.record("Discord Social SDK initialization failed")
            publishCurrentSession()
            return false
        }
        PresenceDiagnostics.record("Discord Social SDK initialized; Android package=${BuildConfig.APPLICATION_ID}")

        if (!stalePresenceClearedForProcess) {
            current.clear()
            stalePresenceClearedForProcess = true
        }
        // The media listener may have discovered a track before the SDK became ready.
        // Force reconciliation even when the payload itself has not changed.
        publishCurrentSession()
        schedulePresenceHeartbeat()
        retryTask?.let(retryHandler::removeCallbacks)
        retryTask = null
        if (desiredPayload != null && inFlightPayload == null) sendDesiredPayload()
        return true
    }

    private fun registerNetworkRecovery(context: Context) {
        if (networkCallback != null) return
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val previous = activeNetwork
                val firstObservation = !hasObservedNetwork
                hasObservedNetwork = true
                activeNetwork = network
                PresenceDiagnostics.record("Network available")
                if (firstObservation && desiredPayload == null) return
                if (!firstObservation && previous == network) return
                retryHandler.post {
                    synchronized(this@DiscordPresenceRuntime) {
                        if (desiredPayload == null) return@synchronized
                        PresenceDiagnostics.record("Network changed; refreshing latest Discord Rich Presence")
                        resultCheck?.let(retryHandler::removeCallbacks)
                        resultCheck = null
                        inFlightPayload = null
                        inFlightRequestId = 0L
                        inFlightStartedAtMs = 0L
                        val current = bridge
                        if (current != null && current.restart()) {
                            lastSuccessfulPayload = null
                            sendDesiredPayload()
                        } else {
                            PresenceDiagnostics.record("Discord SDK restart after network change failed")
                            scheduleRetry()
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                if (activeNetwork == network) {
                    activeNetwork = null
                    PresenceDiagnostics.record("Active network lost")
                }
            }
        }
        runCatching {
            manager.registerDefaultNetworkCallback(callback)
            connectivityManager = manager
            networkCallback = callback
            PresenceDiagnostics.record("Network recovery listener registered")
        }.onFailure {
            PresenceDiagnostics.record("Network recovery listener unavailable: ${it.javaClass.simpleName}")
        }
    }

    @Synchronized
    fun setEnabled(value: Boolean, prefs: SharedPreferences) {
        musicEnabled = value
        PresenceDiagnostics.record(if (value) "Rich Presence enabled by user" else "Rich Presence disabled by user")
        prefs.edit().putBoolean("discordPresenceEnabled", value).apply()
        publishCurrentSession()
    }

    fun onTrackChanged(track: MusicTrack?) {
        if (taskDismissed) {
            PresenceDiagnostics.record("Track update ignored because the app task was marked dismissed")
            return
        }
        publishTrack(track)
    }

    /**
     * Called when Android removes the app task from Recents. Clear Discord RPC
     * and detach its process-wide workers so the notification listener cannot
     * republish a stale track after the UI task has been dismissed.
     */
    @Synchronized
    fun onAppTaskRemoved() {
        taskDismissed = true
        pendingClearTask?.let(retryHandler::removeCallbacks)
        pendingClearTask = null
        clearPendingUpdates()
        val current = bridge
        current?.clear()
        current?.close()
        bridge = null
        networkCallback?.let { callback ->
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        connectivityManager = null
        activeNetwork = null
        hasObservedNetwork = false
        PresenceDiagnostics.record("App task removed; Discord Rich Presence cleared and runtime stopped")
    }

    @Synchronized
    private fun publishCurrentSession() {
        publishTrack(MusicSessionState.track.value)
    }

    @Synchronized
    fun testPlayingCompatibility(forcePlayingActivity: Boolean = true, minimalPayload: Boolean = false, diagnosticField: String = "full"): Boolean {
        val track = MusicSessionState.track.value
        val current = bridge
        if (!musicEnabled || track == null || current == null) {
            PresenceDiagnostics.record("Full-payload/no-platform test unavailable: presence disabled, no active track, or SDK bridge missing")
            return false
        }
        if (!current.isInitialized && !current.initialize()) {
            PresenceDiagnostics.record("Full-payload/no-platform test could not initialize SDK: ${current.lastError ?: "unknown error"}")
            return false
        }
        val payload = DiscordPresenceMapper.fromTrack(track, System.currentTimeMillis() / 1_000L)
        if (payload == null) {
            PresenceDiagnostics.record("Source-name-only test unavailable: current media track has no title")
            return false
        }

        // Supersede any request currently being observed. Native request IDs
        // prevent a late callback from the older request replacing this result.
        resultCheck?.let(retryHandler::removeCallbacks)
        resultCheck = null
        inFlightPayload = null
        inFlightRequestId = 0L
        inFlightStartedAtMs = 0L
        inFlightMinimalTest = false

        desiredPayload = payload
        desiredForcePlaying = forcePlayingActivity
        lastSuccessfulPayload = null
        retryTask?.let(retryHandler::removeCallbacks)
        retryTask = null
        inFlightPayload = payload
        inFlightForcePlaying = forcePlayingActivity
        inFlightMinimalTest = true
        inFlightRequestId = nextRequestId++
        inFlightStartedAtMs = android.os.SystemClock.elapsedRealtime()

        val includeTimestamps = !minimalPayload && diagnosticField in setOf("full", "timestamps")
        val includeArtwork = !minimalPayload && diagnosticField in setOf("full", "artwork")
        val includeButton = !minimalPayload && diagnosticField in setOf("full", "button")
        // This must be a genuinely minimal SDK request: no Activity::SetName,
        // supported-platform metadata, timestamps, assets or buttons.
        // Previously the "minimal" test still went through publish(), which always
        // overrode the activity name and therefore was not the documented smoke test.
        val queued = if (minimalPayload) {
            current.testMinimalPresence(inFlightRequestId)
        } else {
            current.publish(
                details = payload.details,
                state = payload.state,
                sourceAppName = payload.sourceAppName,
                startTimestampSeconds = if (includeTimestamps) payload.startTimestampSeconds else null,
                endTimestampSeconds = if (includeTimestamps) payload.endTimestampSeconds else null,
                artworkUrl = if (includeArtwork) payload.artworkUrl else null,
                buttonUrl = if (includeButton) payload.buttonUrl else null,
                forcePlayingActivity = forcePlayingActivity,
                includeSupportedPlatforms = false,
                requestId = inFlightRequestId
            )
        }
        if (!queued) {
            inFlightPayload = null
            inFlightRequestId = 0L
            inFlightStartedAtMs = 0L
            inFlightMinimalTest = false
            PresenceDiagnostics.record("Full-payload/no-platform test handoff failed: ${current.lastError ?: "unknown error"}")
            scheduleRetry()
            return false
        }

        PresenceDiagnostics.record("Diagnostic field set: $diagnosticField")
        PresenceDiagnostics.record(
            if (minimalPayload) "Canonical minimal Playing payload sent: no app-name override, platform metadata or optional fields"
            else "Full music payload sent as ${if (forcePlayingActivity) "Playing" else "Listening"} without SetSupportedPlatforms; timestamps, artwork and button included"
        )
        scheduleResultCheck()
        return true
    }

    @Synchronized
    private fun publishTrack(track: MusicTrack?, forcePlayingActivity: Boolean = false) {
        val current = bridge
        if (!musicEnabled) {
            pendingClearTask?.let(retryHandler::removeCallbacks)
            pendingClearTask = null
            PresenceDiagnostics.record("Presence cleared: feature disabled")
            clearPendingUpdates()
            current?.clear()
            return
        }

        if (track == null) {
            // NotificationListenerService can briefly disconnect/rebind while a
            // media session is still playing. Do not erase a valid Discord
            // activity during that short recovery window.
            if (desiredPayload != null && pendingClearTask == null) {
                PresenceDiagnostics.record("Media session temporarily unavailable; delaying Presence clear")
                val clearTask = Runnable {
                    synchronized(this@DiscordPresenceRuntime) {
                        pendingClearTask = null
                        if (musicEnabled && MusicSessionState.track.value == null) {
                            PresenceDiagnostics.record("Presence cleared: no active media session after recovery grace period")
                            clearPendingUpdates()
                            bridge?.clear()
                        } else if (MusicSessionState.track.value != null) {
                            PresenceDiagnostics.record("Media session recovered; keeping Rich Presence")
                        }
                    }
                }
                pendingClearTask = clearTask
                retryHandler.postDelayed(clearTask, MEDIA_SESSION_CLEAR_GRACE_MS)
            } else if (desiredPayload == null) {
                PresenceDiagnostics.record("No active media session; no Presence to clear")
            }
            return
        }

        pendingClearTask?.let(retryHandler::removeCallbacks)
        pendingClearTask = null

        val now = System.currentTimeMillis() / 1_000L
        val payload = DiscordPresenceMapper.fromTrack(track, now) ?: run {
            PresenceDiagnostics.record("Presence mapper returned no payload for source package=${track.packageName}")
            clearPendingUpdates()
            current?.clear()
            return
        }

        if (payload == desiredPayload && forcePlayingActivity == desiredForcePlaying) {
            return
        }

        desiredPayload = payload
        desiredForcePlaying = forcePlayingActivity
        schedulePresenceHeartbeat()
        retryAttempt = 0
        retryTask?.let(retryHandler::removeCallbacks)
        retryTask = null

        Log.i("YMusenceDiscord", "Queueing latest track from package=${track.packageName}; buttonAvailable=${payload.buttonUrl != null}; source=${payload.sourceAppName}")
        val buttonHost = payload.buttonUrl?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() } ?: "none"
        val activityType = if (forcePlayingActivity) "Playing (compatibility test)" else "Listening"
        PresenceDiagnostics.record("Presence requested: type=$activityType; source=${payload.sourceAppName}; package=${track.packageName}; buttonAvailable=${payload.buttonUrl != null}; buttonHost=$buttonHost; playing=${track.isPlaying}")

        // Do not issue concurrent SDK updates. If the track changes while one
        // request is pending, its callback will trigger publication of this latest payload.
        if (inFlightPayload == null) sendDesiredPayload()
    }

    @Synchronized
    private fun sendDesiredPayload() {
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) {
            PresenceDiagnostics.record("Rich Presence delivery skipped: Discord Social SDK is not packaged")
            return
        }
        val current = bridge ?: run {
            PresenceDiagnostics.record("Presence retained for retry: Discord SDK bridge is not initialized")
            scheduleRetry()
            return
        }
        if (!current.isInitialized && !current.initialize()) {
            PresenceDiagnostics.record("Discord SDK initialization retry failed: ${current.lastError ?: "unknown error"}")
            scheduleRetry()
            return
        }
        val payload = desiredPayload ?: return
        val forcePlaying = desiredForcePlaying
        if (payload == lastSuccessfulPayload && forcePlaying == lastSuccessfulForcePlaying) return

        inFlightPayload = payload
        inFlightForcePlaying = forcePlaying
        inFlightRequestId = nextRequestId++
        inFlightStartedAtMs = android.os.SystemClock.elapsedRealtime()
        inFlightMinimalTest = false
        val queued = current.publish(
            details = payload.details,
            state = payload.state,
            sourceAppName = payload.sourceAppName,
            startTimestampSeconds = payload.startTimestampSeconds,
            endTimestampSeconds = payload.endTimestampSeconds,
            artworkUrl = payload.artworkUrl,
            buttonUrl = payload.buttonUrl,
            forcePlayingActivity = forcePlaying,
            includeSupportedPlatforms = true,
            requestId = inFlightRequestId
        )
        if (queued) {
            PresenceDiagnostics.record("Presence update handed to native Discord SDK; awaiting callback")
            scheduleResultCheck()
        } else {
            inFlightPayload = null
            inFlightRequestId = 0L
            inFlightStartedAtMs = 0L
            PresenceDiagnostics.record("Presence handoff failed: ${current.lastError ?: "unknown error"}")
            scheduleRetry()
        }
    }

    private fun scheduleResultCheck() {
        resultCheck?.let(retryHandler::removeCallbacks)
        val check = object : Runnable {
            override fun run() {
                synchronized(this@DiscordPresenceRuntime) {
                    val expected = inFlightPayload ?: return
                    val current = bridge ?: return
                    val result = current.lastNativePresenceResult().orEmpty()
                    val requestId = inFlightRequestId
                    val requestPrefix = "$requestId:"
                    when {
                        result.startsWith("SUCCESS:$requestPrefix") -> {
                            resultCheck = null
                            val wasMinimalTest = inFlightMinimalTest
                            inFlightPayload = null
                            inFlightRequestId = 0L
                            inFlightStartedAtMs = 0L
                            inFlightMinimalTest = false
                            retryAttempt = 0
                            if (wasMinimalTest) {
                                // Keep the minimal test activity visible long enough
                                // to inspect from another Discord account, then restore
                                // the full music payload automatically.
                                lastSuccessfulPayload = null
                                lastSuccessfulForcePlaying = false
                                desiredForcePlaying = false
                                PresenceDiagnostics.record("SDK callback returned SUCCESS for minimal test; this confirms SDK acceptance only, not Discord display; restoring normal Listening presence in 10 seconds")
                                val restore = Runnable {
                                    synchronized(this@DiscordPresenceRuntime) {
                                        retryTask = null
                                        if (musicEnabled && desiredPayload != null && inFlightPayload == null) {
                                            sendDesiredPayload()
                                        }
                                    }
                                }
                                retryTask?.let(retryHandler::removeCallbacks)
                                retryTask = restore
                                retryHandler.postDelayed(restore, MINIMAL_TEST_HOLD_MS)
                            } else {
                                lastSuccessfulPayload = expected
                                lastSuccessfulForcePlaying = inFlightForcePlaying
                                PresenceDiagnostics.record("Discord SDK callback returned SUCCESS; actual activity visibility in the Discord client is not verified")
                                if (desiredPayload != lastSuccessfulPayload ||
                                    desiredForcePlaying != lastSuccessfulForcePlaying
                                ) {
                                    sendDesiredPayload()
                                }
                            }
                        }
                        result.startsWith("FAILED:$requestPrefix") -> {
                            resultCheck = null
                            val hasNewerDesiredState = desiredPayload != expected ||
                                desiredForcePlaying != inFlightForcePlaying
                            inFlightPayload = null
                            inFlightRequestId = 0L
                            inFlightStartedAtMs = 0L
                            inFlightMinimalTest = false
                            if (hasNewerDesiredState) {
                                // Never make the newest track wait behind retries for an older one.
                                PresenceDiagnostics.record("Older Rich Presence request failed; sending latest desired track immediately")
                                sendDesiredPayload()
                            } else if (result.contains("retryable=true")) {
                                PresenceDiagnostics.record("Discord SDK reported a retryable Rich Presence failure")
                                scheduleRetry()
                            } else {
                                PresenceDiagnostics.record("Discord SDK reported a non-retryable Rich Presence failure: $result")
                                // Keep a slow reconciliation attempt so a later Discord
                                // launch/sign-in can recover without reopening R.MusEnce.
                                retryAttempt = 5
                                scheduleRetry()
                            }
                        }
                        else -> {
                            val elapsed = android.os.SystemClock.elapsedRealtime() - inFlightStartedAtMs
                            if (elapsed >= REQUEST_TIMEOUT_MS) {
                                PresenceDiagnostics.record("Discord SDK request timed out; restarting native client")
                                inFlightPayload = null
                                inFlightRequestId = 0L
                                inFlightStartedAtMs = 0L
                                inFlightMinimalTest = false
                                resultCheck = null
                                if (current.restart()) {
                                    lastSuccessfulPayload = null
                                    PresenceDiagnostics.record("Discord SDK client restarted after timeout")
                                    sendDesiredPayload()
                                } else {
                                    PresenceDiagnostics.record("Discord SDK restart failed: " + (current.lastError ?: "unknown error"))
                                    scheduleRetry()
                                }
                            } else {
                                scheduleResultCheck()
                            }
                        }
                    }
                }
            }
        }
        resultCheck = check
        retryHandler.postDelayed(check, RESULT_CHECK_INTERVAL_MS)
    }

    @Synchronized
    private fun scheduleRetry() {
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE || desiredPayload == null || retryTask != null) return
        val delay = (RETRY_BASE_DELAY_MS * (1L shl retryAttempt.coerceAtMost(5)))
            .coerceAtMost(RETRY_MAX_DELAY_MS)
        retryAttempt = (retryAttempt + 1).coerceAtMost(6)
        PresenceDiagnostics.record("Scheduling Rich Presence retry in ${delay}ms (attempt $retryAttempt)")
        val task = Runnable {
            synchronized(this@DiscordPresenceRuntime) {
                retryTask = null
                if (inFlightPayload == null && desiredPayload != null) sendDesiredPayload()
            }
        }
        retryTask = task
        retryHandler.postDelayed(task, delay)
    }

    /**
     * Discord can accept an update locally and later lose the published activity
     * without delivering a failure callback. Periodically reconcile the latest
     * desired payload so a silent RPC disconnect cannot leave presence missing.
     */
    @Synchronized
    private fun schedulePresenceHeartbeat() {
        heartbeatTask?.let(retryHandler::removeCallbacks)
        if (!musicEnabled || desiredPayload == null) {
            heartbeatTask = null
            return
        }
        val task = object : Runnable {
            override fun run() {
                synchronized(this@DiscordPresenceRuntime) {
                    heartbeatTask = null
                    if (!musicEnabled || desiredPayload == null) return
                    if (inFlightPayload == null) {
                        lastSuccessfulPayload = null
                        PresenceDiagnostics.record("Presence heartbeat: reconciling latest active track")
                        sendDesiredPayload()
                    } else {
                        val age = android.os.SystemClock.elapsedRealtime() - inFlightStartedAtMs
                        if (age >= REQUEST_TIMEOUT_MS) {
                            PresenceDiagnostics.record("Presence heartbeat found a stuck SDK request; restarting native client")
                            resultCheck?.let(retryHandler::removeCallbacks)
                            resultCheck = null
                            inFlightPayload = null
                            inFlightRequestId = 0L
                            inFlightStartedAtMs = 0L
                            val current = bridge
                            if (current != null && current.restart()) {
                                lastSuccessfulPayload = null
                                sendDesiredPayload()
                            } else {
                                PresenceDiagnostics.record("Presence heartbeat could not restart Discord SDK")
                                scheduleRetry()
                            }
                        }
                    }
                    schedulePresenceHeartbeat()
                }
            }
        }
        heartbeatTask = task
        retryHandler.postDelayed(task, PRESENCE_HEARTBEAT_INTERVAL_MS)
    }

    @Synchronized
    private fun clearPendingUpdates() {
        resultCheck?.let(retryHandler::removeCallbacks)
        retryTask?.let(retryHandler::removeCallbacks)
        heartbeatTask?.let(retryHandler::removeCallbacks)
        pendingClearTask?.let(retryHandler::removeCallbacks)
        resultCheck = null
        retryTask = null
        heartbeatTask = null
        pendingClearTask = null
        desiredPayload = null
        inFlightPayload = null
        inFlightRequestId = 0L
        inFlightStartedAtMs = 0L
        inFlightMinimalTest = false
        lastSuccessfulPayload = null
        desiredForcePlaying = false
        inFlightForcePlaying = false
        lastSuccessfulForcePlaying = false
        retryAttempt = 0
    }

    fun lastError(): String? = bridge?.lastError

    fun lastNativeResult(): String? = bridge?.lastNativePresenceResult()

    @Synchronized
    fun diagnosticsState(): String {
        val requestAge = if (inFlightPayload != null && inFlightStartedAtMs > 0L) {
            (android.os.SystemClock.elapsedRealtime() - inFlightStartedAtMs).coerceAtLeast(0L)
        } else 0L
        return listOf(
            "SDK initialized: ${bridge?.isInitialized == true}",
            "Network callback registered: ${networkCallback != null}",
            "Network available: ${activeNetwork != null}",
            "Music enabled: $musicEnabled",
            "App task dismissed: $taskDismissed",
            "Desired update pending: ${desiredPayload != null}",
            "SDK request in flight: ${inFlightPayload != null}",
            "Current request ID: $inFlightRequestId",
            "Current request age ms: $requestAge",
            "Retry attempt: $retryAttempt",
            "Result polling active: ${resultCheck != null}",
            "Retry task scheduled: ${retryTask != null}",
            "Heartbeat scheduled: ${heartbeatTask != null}",
            "Last successful payload available: ${lastSuccessfulPayload != null}",
            "Last native SDK result: ${bridge?.lastNativePresenceResult().orEmpty().ifBlank { "unavailable" }}",
            "Native callback telemetry: ${bridge?.nativeDiagnostics().orEmpty().ifBlank { "unavailable" }}"
        ).joinToString("\n")
    }

    private const val RESULT_CHECK_INTERVAL_MS = 1_500L
    private const val REQUEST_TIMEOUT_MS = 15_000L
    private const val PRESENCE_HEARTBEAT_INTERVAL_MS = 30_000L
    private const val MEDIA_SESSION_CLEAR_GRACE_MS = 6_000L
    private const val MINIMAL_TEST_HOLD_MS = 10_000L
    private const val RETRY_BASE_DELAY_MS = 2_000L
    private const val RETRY_MAX_DELAY_MS = 60_000L
}
