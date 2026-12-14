package ru.rbarty.ymusence.media

import android.content.ComponentName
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

data class MusicTrack(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val sourceAppName: String = "",
    val isPlaying: Boolean = false,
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
        mutableTrack.value = value
        ru.rbarty.ymusence.presence.DiscordPresenceRuntime.onTrackChanged(value)
    }
}

class MusicSessionListener : NotificationListenerService() {
    private lateinit var sessionManager: MediaSessionManager
    private val controllers = mutableMapOf<MediaController, MediaController.Callback>()
    // Keep a dismissed player suppressed even if Android reposts its media notification.
    // Re-enable it only after the same app reports a genuinely newer PLAYING state.
    private val dismissedPackages = mutableSetOf<String>()
    private val dismissedPlaybackUpdates = mutableMapOf<String, Long>()
    // A paused player remains visible for five minutes, then its presence is suppressed
    // until Android reports that playback has genuinely resumed.
    private val expiredPausedPackages = mutableSetOf<String>()
    private var pendingPausedPackage: String? = null
    private val pausedPresenceTimeout = Runnable {
        val packageName = pendingPausedPackage ?: return@Runnable
        pendingPausedPackage = null
        val currentTrack = MusicSessionState.track.value
        if (currentTrack?.packageName == packageName && !currentTrack.isPlaying) {
            expiredPausedPackages.add(packageName)
            MusicSessionState.publish(null)
            refresh()
        }
    }
    private var sessionsListenerRegistered = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressTicker = object : Runnable {
        override fun run() {
            if (!::sessionManager.isInitialized) return
            refresh()
        }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
        updateSessions(sessions.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        sessionManager = getSystemService(MediaSessionManager::class.java)
        sessionManager.addOnActiveSessionsChangedListener(
            sessionsChanged,
            ComponentName(this, MusicSessionListener::class.java)
        )
        sessionsListenerRegistered = true
        refresh()
    }

    override fun onListenerDisconnected() {
        stopTracking()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
    }

    private fun stopTracking() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.removeCallbacks(pausedPresenceTimeout)
        pendingPausedPackage = null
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
        // A dismissed media notification means the user closed that player,
        // not merely paused it. Android may keep its MediaSession alive.
        if (sbn != null && isMediaNotification(sbn)) {
            dismissedPackages.add(sbn.packageName)
            val lastUpdate = runCatching {
                sessionManager.getActiveSessions(
                    ComponentName(this, MusicSessionListener::class.java)
                ).filter { it.packageName == sbn.packageName }
                    .maxOfOrNull { it.playbackState?.lastPositionUpdateTime ?: 0L }
            }.getOrNull() ?: 0L
            dismissedPlaybackUpdates[sbn.packageName] = lastUpdate

            // Clear the exact track immediately when its media notification is dismissed.
            // Do not wait for getActiveSessions(): Android may keep the dismissed
            // MediaSession in that list for a while, which can otherwise leave the
            // previous track published in Discord.
            if (MusicSessionState.track.value?.packageName == sbn.packageName) {
                MusicSessionState.publish(null)
            }
        }
        refresh()
    }

    private fun refresh() {
        if (!::sessionManager.isInitialized) return
        updateSessions(sessionManager.getActiveSessions(
            ComponentName(this, MusicSessionListener::class.java)
        ))
    }

    private fun updateSessions(sessions: List<MediaController>) {
        // A later PLAYING update means the user started playback again after
        // dismissing the notification; only then may that app publish again.
        sessions.forEach { controller ->
            val packageName = controller.packageName
            val dismissedAt = dismissedPlaybackUpdates[packageName] ?: return@forEach
            val playback = controller.playbackState
            if (playback?.state == PlaybackState.STATE_PLAYING &&
                playback.lastPositionUpdateTime > dismissedAt) {
                dismissedPackages.remove(packageName)
                dismissedPlaybackUpdates.remove(packageName)
            }
            if (playback?.state == PlaybackState.STATE_PLAYING) {
                expiredPausedPackages.remove(packageName)
            }
        }
        val visibleSessions = sessions.filterNot {
            it.packageName in dismissedPackages ||
                it.packageName in expiredPausedPackages ||
                isVideoSession(it)
        }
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
                controllers[controller] = callback
                controller.registerCallback(callback)
            }
        }

        val selected = selectPreferredSession(visibleSessions)
        val metadata = selected?.metadata
        if (selected == null || metadata == null) {
            MusicSessionState.publish(null)
            updateProgressTicker(isPlaying = false)
            updatePausedPresenceTimeout(packageName = null, isPlaying = false)
            return
        }

        val isPlaying = selected.playbackState?.state == PlaybackState.STATE_PLAYING
        MusicSessionState.publish(
            MusicTrack(
                title = metadata.firstNonBlankText(
                    MediaMetadata.METADATA_KEY_TITLE,
                    MediaMetadata.METADATA_KEY_DISPLAY_TITLE
                ),
                artist = metadata.firstNonBlankText(
                    MediaMetadata.METADATA_KEY_ARTIST,
                    MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                    MediaMetadata.METADATA_KEY_AUTHOR
                ),
                album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
                packageName = selected.packageName,
                sourceAppName = runCatching {
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(selected.packageName, 0)
                    ).toString()
                }.getOrDefault(selected.packageName),
                isPlaying = isPlaying,
                positionMs = selected.playbackState?.let { playback ->
                    estimatePlaybackPositionMs(
                        basePositionMs = playback.position,
                        lastUpdateElapsedRealtimeMs = playback.lastPositionUpdateTime,
                        nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                        playbackSpeed = playback.playbackSpeed,
                        isPlaying = playback.state == PlaybackState.STATE_PLAYING
                    )
                } ?: 0L,
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
                artwork = metadata.firstArtwork(),
                artworkUrl = metadata.firstExternalUri(
                    MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                    MediaMetadata.METADATA_KEY_ART_URI
                ),
                mediaUrl = metadata.firstExternalUri(MediaMetadata.METADATA_KEY_MEDIA_URI)
            )
        )
        updateProgressTicker(isPlaying)
        updatePausedPresenceTimeout(selected.packageName, isPlaying)
    }

    private fun updatePausedPresenceTimeout(packageName: String?, isPlaying: Boolean) {
        if (packageName == null || isPlaying) {
            mainHandler.removeCallbacks(pausedPresenceTimeout)
            pendingPausedPackage = null
            return
        }
        if (pendingPausedPackage == packageName) return

        mainHandler.removeCallbacks(pausedPresenceTimeout)
        pendingPausedPackage = packageName
        mainHandler.postDelayed(pausedPresenceTimeout, PAUSED_PRESENCE_TIMEOUT_MS)
    }

    private fun isVideoSession(controller: MediaController): Boolean {
        val knownVideoPackages = setOf(
            "com.google.android.youtube",
            "com.google.android.youtube.tv",
            "ru.rutube.app",
            "org.videolan.vlc",
            "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro",
            "com.brouken.player"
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

    private fun selectPreferredSession(sessions: List<MediaController>): MediaController? {
        val candidates = sessions.filter { controller ->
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
                playbackState !in setOf(
                    PlaybackState.STATE_NONE,
                    PlaybackState.STATE_STOPPED,
                    PlaybackState.STATE_ERROR
                ) &&
                (playbackState != PlaybackState.STATE_PAUSED || hasPlayerNotification)
        }

        // If several players are active, prefer the session with the freshest
        // playback update instead of relying on the system's list ordering.
        return candidates
            .filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            .maxByOrNull { it.playbackState?.lastPositionUpdateTime ?: 0L }
            ?: candidates.maxByOrNull {
                it.playbackState?.lastPositionUpdateTime ?: 0L
            }
    }

    private fun updateProgressTicker(isPlaying: Boolean) {
        // Some media apps resume after audio focus is returned without reliably
        // notifying MediaController callbacks. Keep polling while idle/paused too,
        // so automatic resume is detected even if Android drops that callback.
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.postDelayed(
            progressTicker,
            if (isPlaying) PLAYING_REFRESH_INTERVAL_MS else IDLE_REFRESH_INTERVAL_MS
        )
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

    private companion object {
        const val PLAYING_REFRESH_INTERVAL_MS = 1000L
        const val IDLE_REFRESH_INTERVAL_MS = 2000L
        const val PAUSED_PRESENCE_TIMEOUT_MS = 5 * 60 * 1000L
    }

    private fun clearControllers() {
        controllers.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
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
