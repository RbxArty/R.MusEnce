package ru.rbarty.ymusence.media

import ru.rbarty.ymusence.presence.AppDiagnostics

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.content.pm.ApplicationInfo
import android.media.MediaMetadata
import android.app.Notification
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt
import java.util.concurrent.ConcurrentHashMap

data class MusicTrack(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val sourceAppName: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artwork: Bitmap? = null,
    val artworkUrl: String? = null,
    val mediaUrl: String? = null
)

object MusicSessionState {
    private val mutableTrack = MutableStateFlow<MusicTrack?>(null)
    val track = mutableTrack.asStateFlow()
    internal fun publish(value: MusicTrack?) {
        // Normalize once at the shared publication boundary so every in-app
        // surface, statistics and Rich Presence receive the same clean metadata.
        val normalized = value?.copy(
            title = TrackMetadataSanitizer.cleanTitle(value.title),
            artist = TrackMetadataSanitizer.cleanArtist(value.artist),
            album = TrackMetadataSanitizer.cleanOptional(value.album)
        )
        ListeningStatsStore.record(normalized)
        mutableTrack.value = normalized
        ru.rbarty.ymusence.presence.DiscordPresenceRuntime.onTrackChanged(normalized)
    }
}

class MusicSessionListener : NotificationListenerService() {
    private lateinit var sessionManager: MediaSessionManager
    private val controllers = mutableMapOf<MediaController, MediaController.Callback>()
    // Suppress the session while the built-in player owns audio focus, but accept
    // an explicit return to PLAYING even when Android reuses the same MediaSession.
    private val takeoverPausedPackages = ConcurrentHashMap.newKeySet<String>()
    private val takeoverObservedMissingPackages = ConcurrentHashMap.newKeySet<String>()
    private val takeoverObservedPausedPackages = ConcurrentHashMap.newKeySet<String>()
    private val takeoverLastPositions = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val takeoverSuppressedAt = ConcurrentHashMap<String, Long>()
    // External PAUSED sessions are accepted only after this process has observed
    // that package actively playing. This prevents Android-restored stale sessions
    // from reappearing after an app/service restart or update.
    private val externalPackagesObservedPlayingThisRun = ConcurrentHashMap.newKeySet<String>()

    private fun restoreTakeoverPausedPackages() {
        // Takeover suppression is intentionally process-local. Persisting it across
        // app updates/restarts can permanently hide a player's newly started
        // STATE_PLAYING session when Android keeps the same MediaSession alive.
        // Old PAUSED sessions remain protected independently by
        // externalPackagesObservedPlayingThisRun: they are ignored until this
        // process has observed that package genuinely playing.
        val preferences = getSharedPreferences("presence_draft", Context.MODE_PRIVATE)
        val hadPersistedLocks = preferences.getStringSet(
            "takeover_paused_packages", emptySet()
        ).orEmpty().isNotEmpty()
        takeoverPausedPackages.clear()
        takeoverObservedMissingPackages.clear()
        takeoverObservedPausedPackages.clear()
        takeoverLastPositions.clear()
        takeoverSuppressedAt.clear()
        preferences.edit().remove("takeover_paused_packages").apply()
        if (hadPersistedLocks) {
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Cleared stale persisted external takeover locks on process start"
            )
        }
    }

    private fun persistTakeoverPausedPackages() {
        val saved = takeoverPausedPackages.mapNotNull { pkg ->
            takeoverSuppressedAt[pkg]?.let { "$pkg|$it" }
        }.toSet()
        getSharedPreferences("presence_draft", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("takeover_paused_packages", saved)
            .apply()
    }

    private fun markTakeoverPaused(packageName: String) {
        takeoverPausedPackages.add(packageName)
        takeoverObservedMissingPackages.remove(packageName)
        takeoverObservedPausedPackages.remove(packageName)
        takeoverLastPositions.remove(packageName)
        takeoverSuppressedAt[packageName] = SystemClock.elapsedRealtime()
        persistTakeoverPausedPackages()
    }

    private fun updateTakeoverSuppression(sessions: List<MediaController>) {
        takeoverPausedPackages.toList().forEach { pkg ->
            val packageSessions = sessions.filter { it.packageName == pkg }
            if (packageSessions.isEmpty()) {
                // The old MediaSession was actually removed. Keep the lock armed;
                // a future, newly-created active session is a fresh launch.
                takeoverObservedMissingPackages.add(pkg)
                return@forEach
            }
            val packageStates = packageSessions.mapNotNull { it.playbackState?.state }.toSet()
            if (packageStates.any { it in setOf(
                    PlaybackState.STATE_PAUSED,
                    PlaybackState.STATE_STOPPED,
                    PlaybackState.STATE_NONE
                ) }) {
                takeoverObservedPausedPackages.add(pkg)
            }
            val now = SystemClock.elapsedRealtime()
            val activeControllers = packageSessions.filter { controller ->
                controller.playbackState?.state in setOf(
                    PlaybackState.STATE_PLAYING,
                    PlaybackState.STATE_BUFFERING,
                    PlaybackState.STATE_CONNECTING
                )
            }
            var playbackAdvanced = false
            activeControllers.forEach { controller ->
                val position = controller.playbackState?.position ?: return@forEach
                val previous = takeoverLastPositions.put(pkg, position to now)
                if (previous != null && now - previous.second >= 450L &&
                    position > previous.first + 250L) {
                    playbackAdvanced = true
                }
            }
            val isActiveAgain = activeControllers.isNotEmpty()
            val observedPauseOrRemoval = takeoverObservedPausedPackages.contains(pkg) ||
                takeoverObservedMissingPackages.contains(pkg)
            val suppressionAgeMs = now - (takeoverSuppressedAt[pkg] ?: now)
            val builtInActive = PersonalLibraryPlaybackController.isBuiltInPlaybackActive()
            // Some external players ignore pause and keep reporting PLAYING. Once
            // built-in playback ends, accept that session only if its position is
            // genuinely advancing; a stale session frozen at the end of a track
            // must remain suppressed until the user actually resumes playback.
            if (isActiveAgain && (observedPauseOrRemoval || playbackAdvanced) &&
                suppressionAgeMs >= EXTERNAL_RESUME_UNLOCK_DELAY_MS &&
                !builtInActive) {
                takeoverPausedPackages.remove(pkg)
                takeoverObservedMissingPackages.remove(pkg)
                takeoverObservedPausedPackages.remove(pkg)
                takeoverLastPositions.remove(pkg)
                takeoverSuppressedAt.remove(pkg)
                ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                    "External takeover lock released after verified resumed playback: $pkg; positionAdvanced=$playbackAdvanced"
                )
            }
        }
        persistTakeoverPausedPackages()
    }
    // Keep paused Rich Presence for 10 minutes, then clear it unless playback resumes.
    // Prevent a completed MediaSession that keeps reporting PLAYING at its final
    // position from being republished on the next callback/refresh.
    private var completedTrackKey: String? = null
    private var lastProgressDiagnosticAtMs = 0L
    private var lastSessionSelectionDiagnosticAtMs = 0L
    // MediaSession can briefly disappear or publish null metadata during a track
    // transition. Avoid clearing Discord immediately for a transient gap.
    private var pendingSessionClear: Runnable? = null
    private var pendingPausedPresenceClear: Runnable? = null
    private var pendingPausedPresenceKey: String? = null
    private var expiredPausedPresenceKey: String? = null
    // MediaSession Binder calls can briefly fail while a player or audio route
    // is being recreated (for example, during Bluetooth disconnect/reconnect).
    private val sessionRefreshRetry = Runnable { refresh() }
    // Some media apps dismiss their notification before Android removes the
    // associated paused MediaSession. Re-query after the notification manager
    // has had time to update so an orphaned PAUSED session cannot linger in UI.
    private val notificationRemovalRefresh = Runnable {
        refresh()
        ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
            "Media sessions rechecked after media notification removal"
        )
    }
    // Retry the complete listener setup, not just a media snapshot. A Binder
    // failure while registering the active-sessions listener must not leave
    // tracking half-initialized until the user reopens the app.
    private val listenerSetupRetry = Runnable { setupTracking() }
    private val transientSessionGracePeriod = 2_000L
    private val EXTERNAL_RESUME_UNLOCK_DELAY_MS = 1_500L
    private var sessionsListenerRegistered = false
    private var trackingActive = false
    private var screenReceiverRegistered = false
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON || intent?.action == Intent.ACTION_USER_PRESENT) {
                // Handler callbacks can be deferred by Doze while the display is off.
                // Re-query MediaSession immediately when the device wakes or unlocks.
                mainHandler.removeCallbacks(progressTicker)
                mainHandler.post { refresh() }
            }
        }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressTicker = object : Runnable {
        override fun run() {
            if (!::sessionManager.isInitialized) return
            refresh()
        }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
        // Binder callbacks are not assumed to arrive on the main thread. All
        // controller bookkeeping and Handler scheduling stay serialized here.
        mainHandler.post { updateSessions(sessions.orEmpty()) }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        ListeningStatsStore.initialize(applicationContext)
        mainHandler.post { setupTracking() }
    }

    private fun setupTracking() {
        runCatching {
            if (!::sessionManager.isInitialized) {
                sessionManager = getSystemService(MediaSessionManager::class.java)
            }
            trackingActive = true
            restoreTakeoverPausedPackages()
            if (!sessionsListenerRegistered) {
                sessionManager.addOnActiveSessionsChangedListener(
                    sessionsChanged,
                    ComponentName(this, MusicSessionListener::class.java)
                )
                sessionsListenerRegistered = true
            }
            registerScreenStateReceiver()
            mainHandler.removeCallbacks(listenerSetupRetry)
            mainHandler.removeCallbacks(sessionRefreshRetry)
            refresh()
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Notification Listener connected; media tracking active"
            )
        }.onFailure { error ->
            AppDiagnostics.recordFailure("media_session", "listener_setup_failed", error)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Notification Listener setup failed: ${error.javaClass.simpleName}"
            )
            mainHandler.removeCallbacks(listenerSetupRetry)
            mainHandler.postDelayed(listenerSetupRetry, SESSION_REFRESH_RETRY_MS)
        }
    }

    override fun onListenerDisconnected() {
        stopTracking()
        if (activeInstance === this) activeInstance = null
        super.onListenerDisconnected()
        // Android may temporarily disconnect notification listeners while
        // recreating the service. Explicitly request a rebind instead of        // waiting indefinitely for the next app launch.
        runCatching {
            requestRebind(ComponentName(this, MusicSessionListener::class.java))
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Notification Listener disconnected; rebind requested"
            )
        }.onFailure { error ->
            AppDiagnostics.recordFailure("media_session", "listener_rebind_failed", error)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Notification Listener rebind request failed: ${error.javaClass.simpleName}"
            )
        }
    }

    override fun onDestroy() {
        stopTracking()
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    private fun pauseExternalMusicSessionsForBuiltInPlayback() {
        if (!::sessionManager.isInitialized) return
        runCatching {
            val externalSessions = sessionManager.getActiveSessions(
                ComponentName(this, MusicSessionListener::class.java)
            ).filter { controller ->
                controller.packageName != packageName &&
                    controller.playbackState?.state == PlaybackState.STATE_PLAYING &&
                    isEligibleExternalMusicSession(controller)
            }
            externalSessions.forEach { controller ->
                runCatching {
                    controller.transportControls.pause()
                    markTakeoverPaused(controller.packageName)
                }
            }
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Built-in player requested takeover; paused ${externalSessions.size} active external music session(s)"
            )
        }.onFailure { error ->
            AppDiagnostics.recordFailure("media_session", "external_takeover_failed", error)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Built-in playback takeover could not pause external sessions: ${error.javaClass.simpleName}"
            )
        }
    }

    private fun stopTracking() {
        trackingActive = false
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.removeCallbacks(sessionRefreshRetry)
        mainHandler.removeCallbacks(listenerSetupRetry)
        mainHandler.removeCallbacks(notificationRemovalRefresh)
        pendingSessionClear?.let(mainHandler::removeCallbacks)
        pendingSessionClear = null
        pendingPausedPresenceClear?.let(mainHandler::removeCallbacks)
        pendingPausedPresenceClear = null
        pendingPausedPresenceKey = null
        unregisterScreenStateReceiver()
        if (::sessionManager.isInitialized && sessionsListenerRegistered) {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged)
            sessionsListenerRegistered = false
        }
        clearControllers()
        MusicSessionState.publish(null)
    }

    private fun isMediaNotification(sbn: StatusBarNotification): Boolean =
        sbn.notification.category == Notification.CATEGORY_TRANSPORT ||
            sbn.notification.extras.containsKey("android.mediaSession")

    private fun hasActiveMediaNotification(packageName: String): Boolean =
        runCatching {
            activeNotifications.orEmpty().any { notification ->
                notification.packageName == packageName && isMediaNotification(notification)
            }
        }.getOrDefault(false)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Do not clear dismissal here: media apps may repost a notification
        // while their old MediaSession is still alive after the user swiped it away.
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Notification removal alone is not proof that playback stopped:
        // Android may recreate media notifications during audio-focus changes.
        // Recheck immediately and once more after NotificationManager updates its
        // active list. selectPreferredSession rejects external PAUSED sessions
        // whose media notification has genuinely disappeared.
        refresh()
        if (sbn != null && isMediaNotification(sbn)) {
            mainHandler.removeCallbacks(notificationRemovalRefresh)
            mainHandler.postDelayed(notificationRemovalRefresh, 1_000L)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Media notification removed for ${sbn.packageName}; scheduled delayed session reconciliation"
            )
        }
    }

    private fun registerScreenStateReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenStateReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    private fun refresh() {
        if (!trackingActive || !::sessionManager.isInitialized) return
        val sessions = try {
            sessionManager.getActiveSessions(
                ComponentName(this, MusicSessionListener::class.java)
            )
        } catch (error: Exception) {
            AppDiagnostics.recordFailure("media_session", "session_query_failed", error)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "MediaSession query temporarily failed: ${error.javaClass.simpleName}"
            )
            scheduleSessionRefreshRetry()
            return
        }
        mainHandler.removeCallbacks(sessionRefreshRetry)
        updateSessions(sessions)
    }

    private fun scheduleSessionRefreshRetry() {
        mainHandler.removeCallbacks(sessionRefreshRetry)
        mainHandler.postDelayed(sessionRefreshRetry, SESSION_REFRESH_RETRY_MS)
    }

    private fun updateSessions(sessions: List<MediaController>) {
        if (!trackingActive) return
        try {
            updateSessionsSafely(sessions)
        } catch (error: Exception) {
            // A controller can die between getActiveSessions() and reading its
            // metadata/state. Keep the last known presence and retry the snapshot.
            AppDiagnostics.recordFailure("media_session", "session_snapshot_failed", error)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "MediaSession snapshot temporarily failed: ${error.javaClass.simpleName}"
            )
            scheduleSessionRefreshRetry()
        }
    }

    private fun updateSessionsSafely(sessions: List<MediaController>) {
        updateTakeoverSuppression(sessions)
        val visibleSessions = sessions.filterNot { isVideoSession(it) }
        val current = visibleSessions.toSet()
        controllers.keys.filterNot { it in current }.toList().forEach { controller ->
            controllers.remove(controller)?.let(controller::unregisterCallback)
        }

        visibleSessions.forEach { controller ->
            if (controller !in controllers) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
                    override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
                }
                controller.registerCallback(callback)
                controllers[controller] = callback
            }
        }

        // An external music player taking over must terminate our own MediaPlayer,
        // MediaSession and notification before its metadata is published to Rich Presence.
        val externalPlaybackActive = visibleSessions.any { controller ->
            controller.packageName != packageName &&
                controller.playbackState?.state == PlaybackState.STATE_PLAYING &&
                isEligibleExternalMusicSession(controller)
        }
        if (externalPlaybackActive) {
            PersonalLibraryPlaybackController.stopForExternalPlayback()
        }

        val selectionPool = if (externalPlaybackActive) {
            visibleSessions.filterNot { it.packageName == packageName }
        } else {
            visibleSessions
        }
        val selected = selectPreferredSession(selectionPool)
        val metadata = selected?.metadata
        val selectionNow = SystemClock.elapsedRealtime()
        if (selectionNow - lastSessionSelectionDiagnosticAtMs >= 10_000L) {
            lastSessionSelectionDiagnosticAtMs = selectionNow
            val sessionSummary = selectionPool.take(8).joinToString(",") { controller ->
                val state = controller.playbackState?.state?.toString() ?: "null"
                val hasTitle = controller.metadata?.firstNonBlankText(
                    MediaMetadata.METADATA_KEY_TITLE,
                    MediaMetadata.METADATA_KEY_DISPLAY_TITLE
                ).orEmpty().isNotBlank()
                "${controller.packageName}:state=$state:title=$hasTitle"
            }.ifBlank { "none" }
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "MediaSession selection: visible=${visibleSessions.size}; pool=${selectionPool.size}; " +
                    "externalPlaybackActive=$externalPlaybackActive; selected=${selected?.packageName ?: "none"}; " +
                    "selectedState=${selected?.playbackState?.state ?: "none"}; candidates=$sessionSummary"
            )
        }
        if (selected == null || metadata == null) {
            updateProgressTicker(isPlaying = false)

            val currentPackage = MusicSessionState.track.value?.packageName
            val explicitlyStopped = currentPackage != null && sessions.any { controller ->
                controller.packageName == currentPackage &&
                    controller.playbackState?.state in setOf(
                        PlaybackState.STATE_NONE,
                        PlaybackState.STATE_STOPPED,
                        PlaybackState.STATE_ERROR
                    )
            }
            if (MusicSessionState.track.value != null && !explicitlyStopped) {
                if (pendingSessionClear == null) {                    val clearTask = Runnable {
                        pendingSessionClear = null
                        MusicSessionState.publish(null)
                    }
                    pendingSessionClear = clearTask
                    mainHandler.postDelayed(clearTask, transientSessionGracePeriod)
                }
            } else {
                pendingSessionClear?.let(mainHandler::removeCallbacks)
                pendingSessionClear = null
                MusicSessionState.publish(null)
            }
            return
        }

        pendingSessionClear?.let(mainHandler::removeCallbacks)
        pendingSessionClear = null
        val playbackState = selected.playbackState?.state
        val isPlaying = playbackState == PlaybackState.STATE_PLAYING
        val isBuffering = playbackState == PlaybackState.STATE_BUFFERING ||
            playbackState == PlaybackState.STATE_CONNECTING
        val durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
        val mediaId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty()
        val trackKey = buildString {
            append(selected.packageName)
            append('|')
            append(if (mediaId.isNotBlank()) mediaId else metadata.firstNonBlankText(
                MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE
            ))
            append('|')
            append(metadata.firstNonBlankText(
                MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST
            ))
            append('|')
            append(durationMs)
        }
        val positionMs = selected.playbackState?.let { playback ->
            estimatePlaybackPositionMs(
                basePositionMs = playback.position,
                lastUpdateElapsedRealtimeMs = playback.lastPositionUpdateTime,
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                playbackSpeed = playback.playbackSpeed,
                isPlaying = playback.state == PlaybackState.STATE_PLAYING
            )
        } ?: 0L
        val pausedPresenceKey = "$trackKey|paused"
        if (isPlaying || isBuffering) {
            pendingPausedPresenceClear?.let(mainHandler::removeCallbacks)
            pendingPausedPresenceClear = null
            pendingPausedPresenceKey = null
            expiredPausedPresenceKey = null
        } else {
            if (expiredPausedPresenceKey == pausedPresenceKey) {
                updateProgressTicker(isPlaying = false)
                return
            }
            if (pendingPausedPresenceKey != pausedPresenceKey) {
                pendingPausedPresenceClear?.let(mainHandler::removeCallbacks)
                pendingPausedPresenceKey = pausedPresenceKey
                val clearPausedPresence = Runnable {
                    pendingPausedPresenceClear = null
                    val current = MusicSessionState.track.value
                    if (current != null &&
                        current.packageName == selected.packageName &&
                        !current.isPlaying &&
                        !current.isBuffering
                    ) {
                        expiredPausedPresenceKey = pausedPresenceKey
                        MusicSessionState.publish(null)
                        ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                            "Paused media presence expired after 10 minutes"
                        )
                    }
                }
                pendingPausedPresenceClear = clearPausedPresence
                mainHandler.postDelayed(clearPausedPresence, PAUSED_PRESENCE_TIMEOUT_MS)
            }
        }


        // A new media identity (or a real position reset for a repeated track)
        // releases the completion latch and is allowed to publish normally.
        if (completedTrackKey != null && completedTrackKey != trackKey) {
            completedTrackKey = null
        }
        if (completedTrackKey == trackKey && positionMs <= 3_000L) {
            completedTrackKey = null
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Completed media identity restarted from the beginning"
            )
        }

        // Log real media timing periodically. This distinguishes a player that
        // reports no duration/position from one frozen at the final timestamp.
        val nowElapsed = SystemClock.elapsedRealtime()
        if (durationMs > 0L && nowElapsed - lastProgressDiagnosticAtMs >= 10_000L) {
            lastProgressDiagnosticAtMs = nowElapsed
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Media progress: state=$playbackState; positionMs=$positionMs; durationMs=$durationMs; package=${selected.packageName}"
            )
        }

        // Some players remain STATE_PLAYING at the final frame. Once this media
        // identity is completed, keep it suppressed until a new track appears
        // or the same track genuinely restarts from the beginning.
        val completionToleranceMs = minOf(1_500L, durationMs / 100L)
        val trackReachedEnd = durationMs > 0L &&
            positionMs >= (durationMs - completionToleranceMs).coerceAtLeast(0L)
        if (completedTrackKey == trackKey) {
            updateProgressTicker(isPlaying = false)
            if (MusicSessionState.track.value != null) MusicSessionState.publish(null)
            return
        }
        if (isPlaying && trackReachedEnd) {
            completedTrackKey = trackKey
            updateProgressTicker(isPlaying = false)
            MusicSessionState.publish(null)
            ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                "Media session reached track duration; latched completed track and cleared presence"
            )
            return
        }

        val publishedTrack = MusicTrack(
            title = TrackMetadataSanitizer.cleanTitle(metadata.firstNonBlankText(
                MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE
            )),
            artist = TrackMetadataSanitizer.cleanArtist(metadata.firstNonBlankText(
                MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_AUTHOR
            )),
            album = TrackMetadataSanitizer.cleanOptional(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()),
            packageName = selected.packageName,
            sourceAppName = MediaAppNames.displayName(
                selected.packageName,
                runCatching {
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(selected.packageName, 0)
                    ).toString()
                }.getOrDefault(selected.packageName)
            ),
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            positionMs = positionMs,
            durationMs = durationMs,
            artwork = metadata.firstArtwork(),
            artworkUrl = metadata.firstExternalUri(
                MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                MediaMetadata.METADATA_KEY_ART_URI,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
            ),
            mediaUrl = metadata.firstExternalUri(MediaMetadata.METADATA_KEY_MEDIA_URI)
        )
        val artworkCache = TrackArtworkResolver.cacheFile(
            applicationContext, publishedTrack.packageName, publishedTrack.title, publishedTrack.artist
        )
        val cachedArtworkUrl = TrackArtworkResolver.cachedArtworkUrl(artworkCache)
        val trackWithCachedUrl = if (publishedTrack.artworkUrl.isNullOrBlank() && !cachedArtworkUrl.isNullOrBlank()) {
            publishedTrack.copy(artworkUrl = cachedArtworkUrl)
        } else publishedTrack
        MusicSessionState.publish(trackWithCachedUrl)
        // A local MediaSession bitmap is not a public image URL. Discord needs
        // a remotely reachable URL even when Android already supplied a bitmap.
        if (trackWithCachedUrl.artworkUrl.isNullOrBlank() && trackWithCachedUrl.title.isNotBlank()) {
            resolveMissingArtwork(trackWithCachedUrl)
        }
        updateProgressTicker(isPlaying)
    }

    private fun resolveMissingArtwork(track: MusicTrack) {
        val key = "${track.packageName}|${track.title}|${track.artist}"
        if (!artworkLookupStarted.add(key)) return
        artworkExecutor.execute {
            val destination = TrackArtworkResolver.cacheFile(
                applicationContext, track.packageName, track.title, track.artist
            )
            val artwork = runCatching {
                TrackArtworkResolver.resolve(
                    applicationContext,
                    track.title,
                    track.artist,
                    track.album,
                    track.artworkUrl,
                    destination
                )
            }.getOrNull()
            val resolvedUrl = TrackArtworkResolver.cachedArtworkUrl(destination)
            if (artwork != null || !resolvedUrl.isNullOrBlank()) {
                mainHandler.post {
                    val current = MusicSessionState.track.value
                    if (current != null &&
                        current.packageName == track.packageName &&
                        current.title == track.title &&
                        current.artist == track.artist &&
                        (current.artworkUrl.isNullOrBlank() || current.artwork == null)
                    ) {
                        MusicSessionState.publish(
                            current.copy(
                                artwork = current.artwork ?: artwork,
                                artworkUrl = resolvedUrl ?: current.artworkUrl
                            )
                        )
                        ru.rbarty.ymusence.presence.PresenceDiagnostics.record(
                            "Track artwork URL resolved for ${track.packageName}; bitmapAvailable=${current.artwork != null || artwork != null}"
                        )
                    }
                }
            }
        }
    }

    private fun isEligibleExternalMusicSession(controller: MediaController): Boolean {
        val metadata = controller.metadata ?: return false
        val title = TrackMetadataSanitizer.cleanTitle(metadata.firstNonBlankText(
            MediaMetadata.METADATA_KEY_TITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_TITLE        ))
        return title.isNotBlank() &&
            !isVideoSession(controller) &&
            !isDiscordVoiceSession(controller) &&
            !isVoiceMessageSession(metadata) &&
            !isNonMusicWebSession(controller, metadata)
    }

    private fun isVideoSession(controller: MediaController): Boolean {
        val knownVideoPackages = setOf(
            "com.google.android.youtube",
            "com.google.android.youtube.tv",
            "ru.rutube.app",
            "org.videolan.vlc",
            "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro",
            "com.brouken.player",
            // TikTok exposes videos and LIVE streams as MediaSessions. They are
            // not standalone music-player sessions and must not become track status.
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.ss.android.ugc.aweme"
        )
        if (controller.packageName in knownVideoPackages) return true

        val appInfo = runCatching {
            packageManager.getApplicationInfo(controller.packageName, 0)
        }.getOrNull()
        if (appInfo?.category == ApplicationInfo.CATEGORY_VIDEO) return true

        val appLabel = appInfo?.let {
            runCatching { packageManager.getApplicationLabel(it).toString() }.getOrDefault("")
        }.orEmpty().lowercase()
        if (listOf("video", "movie", "cinema", "theater", "theatre", "кино", "фильм", "видео")
                .any(appLabel::contains)) return true

        return false
    }

    /**
     * Discord's Android client can expose a paused MediaSession while the user
     * is connected to a voice channel. That session is communication state,
     * not music playback, and must never become a paused music Rich Presence.
     */
    private fun isDiscordVoiceSession(controller: MediaController): Boolean {
        val packageName = controller.packageName.lowercase()
        return packageName == "com.discord" ||
            packageName == "com.discord.canary" ||
            packageName == "com.discord.ptb" ||
            packageName.startsWith("com.discord.")
    }

    /**
     * Messaging apps expose voice notes through MediaSession just like songs.
     * Android does not provide a universal "voice message" flag, so only
     * explicit voice-message labels are rejected; app/package-wide blocking
     * and duration heuristics would incorrectly hide music from those apps.
     */
    private fun isVoiceMessageSession(metadata: MediaMetadata): Boolean {
        val searchableMetadata = listOf(
            MediaMetadata.METADATA_KEY_TITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_TITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION,
            MediaMetadata.METADATA_KEY_ARTIST,
            MediaMetadata.METADATA_KEY_AUTHOR,
            MediaMetadata.METADATA_KEY_ALBUM
        ).mapNotNull { key ->
            metadata.getString(key)?.lowercase()?.replace(Regex("[\\u2019’]"), "'")
        }

        val voiceMessageMarkers = listOf(
            "voice message", "voice note", "audio message", "audio note",
            "voice recording", "recorded voice",
            "голосовое сообщение", "голосовое", "аудиосообщение",
            "аудио сообщение", "голосовая запись", "запись голоса",
            "mensaje de voz", "nota de voz", "messaggio vocale",
            "message vocal", "note vocale", "sprachmitteilung",
            "sprachnachricht", "음성 메시지", "音声メッセージ"
        )
        return searchableMetadata.any { value ->
            voiceMessageMarkers.any(value::contains)
        }
    }

    // Browser MediaSessions can represent arbitrary web audio and advertising.
    // Only accept browser playback when metadata identifies a music service.
    private fun isNonMusicWebSession(controller: MediaController, metadata: MediaMetadata): Boolean {
        val rawArtist = metadata.firstNonBlankText(
            MediaMetadata.METADATA_KEY_ARTIST,
            MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
            MediaMetadata.METADATA_KEY_AUTHOR
        ).trim()
        val artistDomain = Regex("(?i)(?:https?://)?(?:www\\.)?((?:[a-z0-9-]+\\.)+[a-z]{2,})")
            .matchEntire(rawArtist)?.groupValues?.getOrNull(1)?.lowercase()
        val artist = TrackMetadataSanitizer.cleanArtist(rawArtist)
        val pkg = controller.packageName.lowercase()
        val browser = listOf("com.android.chrome", "org.mozilla.", "com.sec.android.app.sbrowser",
            "com.microsoft.emmx", "com.opera.", "com.brave.browser", "com.yandex.browser",
            "com.duckduckgo.mobile.android", "com.kiwibrowser.browser", "com.vivaldi.browser")
            .any { pkg.startsWith(it) }
        if (!browser) return false
        val uri = runCatching {
            android.net.Uri.parse(metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI).orEmpty())
        }.getOrNull()
        val host = uri?.host?.lowercase().orEmpty()
        // Some download sites publish their own domain in METADATA_KEY_ARTIST.
        // Treat that as a source label, not an artist, and accept the session
        // when its media URI points back to the same site.
        if (artistDomain != null &&
            (host.isBlank() || host == artistDomain || host.endsWith(".$artistDomain"))
        ) return false
        val musicHosts = setOf("music.yandex.ru", "music.yandex.com", "open.spotify.com",
            "music.apple.com", "music.youtube.com", "soundcloud.com", "deezer.com",
            "tidal.com", "music.amazon.com", "bandcamp.com", "music.vk.com")
        return artist.isBlank() || musicHosts.none { host == it || host.endsWith(".$it") }
    }

    private fun selectPreferredSession(sessions: List<MediaController>): MediaController? {
        sessions.forEach { controller ->
            if (controller.packageName != packageName &&
                controller.playbackState?.state == PlaybackState.STATE_PLAYING &&
                isEligibleExternalMusicSession(controller)
            ) {
                externalPackagesObservedPlayingThisRun.add(controller.packageName)
            }
        }
        val preferences = getSharedPreferences("presence_draft", Context.MODE_PRIVATE)
        val whitelistEnabled = preferences.getBoolean("whitelist_enabled", false)
        val allowedPackages = preferences.getStringSet("whitelist_packages", emptySet()).orEmpty()
        val candidates = sessions.filter { controller ->
            // Hard media-type exclusion must run before the user whitelist:
            // allowing an app never turns video/live sessions into music.
            if (isVideoSession(controller)) return@filter false
            if (whitelistEnabled && controller.packageName !in allowedPackages) return@filter false
            if (controller.packageName in takeoverPausedPackages) return@filter false
            val metadata = controller.metadata ?: return@filter false
            val title = metadata.firstNonBlankText(
                MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE
            )
            val playbackState = controller.playbackState?.state
            // A paused MediaSession can outlive its player notification after
            // Bluetooth output disconnects. Keep normal paused players, but
            // reject orphaned paused sessions whose media notification is gone.
            val hasPlayerNotification = hasActiveMediaNotification(controller.packageName)

            // Ignore explicitly identified voice notes without blocking music
            // from Telegram, WhatsApp, Discord, Instagram, or their clients.
            title.isNotBlank() && !isVoiceMessageSession(metadata) &&
                !isDiscordVoiceSession(controller) &&
                !isNonMusicWebSession(controller, metadata) &&
                playbackState !in setOf(
                    PlaybackState.STATE_NONE,
                    PlaybackState.STATE_STOPPED,
                    PlaybackState.STATE_ERROR
                ) &&
                (playbackState != PlaybackState.STATE_PAUSED ||
                    (hasPlayerNotification && (controller.packageName == packageName ||
                        controller.packageName in externalPackagesObservedPlayingThisRun)))
        }

        // Preserve the known-good R.MusEnce library-session priority from build 819.
        // An active built-in player is authoritative while it owns playback,
        // including paused state; external takeover is handled before selection
        // by stopForExternalPlayback(), which releases this session.
        return candidates.firstOrNull {
            it.packageName == packageName &&
                it.playbackState?.state in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED)
        } ?: candidates.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: candidates.firstOrNull()
    }

    private fun updateProgressTicker(isPlaying: Boolean) {
        mainHandler.removeCallbacks(progressTicker)
        if (isPlaying) {
            mainHandler.postDelayed(progressTicker, 1000L)
        }
    }

    private fun MediaMetadata.firstNonBlankText(vararg keys: String): String =
        keys.firstNotNullOfOrNull { key -> getString(key)?.takeIf(String::isNotBlank) }.orEmpty()

    private fun MediaMetadata.firstExternalUri(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            getString(key)?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
        }

    private fun MediaMetadata.firstArtwork(): Bitmap? {
        val source = getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        return source.downscaledForPreview(maxDimension = 512)
    }

    companion object {
        @Volatile
        private var activeInstance: MusicSessionListener? = null
        private val artworkExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
        private val artworkLookupStarted = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        internal fun pauseExternalSessionsForBuiltInPlayback() {
            activeInstance?.pauseExternalMusicSessionsForBuiltInPlayback()
        }

        private const val PAUSED_PRESENCE_TIMEOUT_MS = 10 * 60 * 1000L
        private const val SESSION_REFRESH_RETRY_MS = 1_500L
    }

    private fun clearControllers() {
        controllers.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        controllers.clear()
    }
}

private fun Bitmap.downscaledForPreview(maxDimension: Int): Bitmap {
    val largestSide = maxOf(width, height)
    if (largestSide <= maxDimension || largestSide <= 0) return this

    val scale = maxDimension.toFloat() / largestSide.toFloat()
    val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
    val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(this, targetWidth, targetHeight, true)
}