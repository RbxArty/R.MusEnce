package ru.rbarty.ymusence.media

import android.content.ComponentName
import android.media.MediaMetadata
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

data class MusicTrack(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artwork: Bitmap? = null
)

object MusicSessionState {
    private val mutableTrack = MutableStateFlow<MusicTrack?>(null)
    val track = mutableTrack.asStateFlow()
    internal fun publish(value: MusicTrack?) { mutableTrack.value = value }
}

class MusicSessionListener : NotificationListenerService() {
    private lateinit var sessionManager: MediaSessionManager
    private val controllers = mutableMapOf<MediaController, MediaController.Callback>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressTicker = object : Runnable {
        override fun run() {
            if (!::sessionManager.isInitialized) return
            refresh()
            mainHandler.postDelayed(this, 1000L)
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
        refresh()
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.postDelayed(progressTicker, 1000L)
    }

    override fun onListenerDisconnected() {
        mainHandler.removeCallbacks(progressTicker)
        if (::sessionManager.isInitialized) {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged)
        }
        clearControllers()
        MusicSessionState.publish(null)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        if (!::sessionManager.isInitialized) return
        updateSessions(sessionManager.getActiveSessions(
            ComponentName(this, MusicSessionListener::class.java)
        ))
    }

    private fun updateSessions(sessions: List<MediaController>) {
        val current = sessions.toSet()
        controllers.keys.filterNot { it in current }.toList().forEach { controller ->
            controllers.remove(controller)?.let(controller::unregisterCallback)
        }

        sessions.forEach { controller ->
            if (controller !in controllers) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
                    override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
                }
                controllers[controller] = callback
                controller.registerCallback(callback)
            }
        }

        val selected = sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: sessions.firstOrNull { it.metadata != null }

        val metadata = selected?.metadata
        if (selected == null || metadata == null) {
            MusicSessionState.publish(null)
            return
        }

        MusicSessionState.publish(
            MusicTrack(
                title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
                album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
                packageName = selected.packageName,
                isPlaying = selected.playbackState?.state == PlaybackState.STATE_PLAYING,
                positionMs = selected.playbackState?.let { playback ->
                    val basePosition = playback.position.coerceAtLeast(0L)
                    if (playback.state == PlaybackState.STATE_PLAYING && playback.lastPositionUpdateTime > 0L) {
                        val elapsed = (SystemClock.elapsedRealtime() - playback.lastPositionUpdateTime).coerceAtLeast(0L)
                        (basePosition + (elapsed * playback.playbackSpeed).toLong()).coerceAtLeast(0L)
                    } else basePosition
                } ?: 0L,
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
                artwork = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            )
        )
    }

    private fun clearControllers() {
        controllers.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        controllers.clear()
    }
}
