package ru.rbarty.ymusence.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Publishes the built-in library MediaSession as an Android media notification.
 * The actual player remains owned by PersonalLibraryPlaybackController; all
 * notification buttons are routed back through the same MediaSession callbacks.
 */
internal class PersonalLibraryMediaNotificationService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var isForeground = false
    private var lastNotificationUpdateAtMs = 0L

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            refreshNotification(force = true)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            refreshNotification(force = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = readSessionToken(intent)
        if (token != null) attachSession(token)

        when (intent?.action) {
            ACTION_PLAY -> controller?.transportControls?.play()
            ACTION_PAUSE -> controller?.transportControls?.pause()
            ACTION_TOGGLE -> {
                val state = controller?.playbackState?.state
                if (state == PlaybackState.STATE_PLAYING) {
                    controller?.transportControls?.pause()
                } else {
                    controller?.transportControls?.play()
                }
            }
            ACTION_STOP -> {
                controller?.transportControls?.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                isForeground = false
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }

        val activeController = controller
        if (activeController == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = buildNotification(activeController)
        if (!isForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForeground = true
        } else {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
        lastNotificationUpdateAtMs = android.os.SystemClock.elapsedRealtime()
        return START_NOT_STICKY
    }

    private fun readSessionToken(intent: Intent?): MediaSession.Token? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_SESSION_TOKEN, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_SESSION_TOKEN)
        }
    }

    private fun attachSession(token: MediaSession.Token) {
        if (controller?.sessionToken == token) return
        controller?.unregisterCallback(controllerCallback)
        controller = runCatching { MediaController(this, token) }.getOrNull()
        controller?.registerCallback(controllerCallback, mainHandler)
    }

    private fun refreshNotification(force: Boolean) {
        if (!isForeground) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && now - lastNotificationUpdateAtMs < 1_000L) return
        val activeController = controller ?: return
        val notification = buildNotification(activeController)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        lastNotificationUpdateAtMs = now
    }

    private fun buildNotification(mediaController: MediaController): Notification {
        val metadata = mediaController.metadata
        val state = mediaController.playbackState?.state
        val isPlaying = state == PlaybackState.STATE_PLAYING
        val title = TrackMetadataSanitizer.cleanTitle(
            metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        ).ifBlank { getString(ru.rbarty.ymusence.R.string.player_title) }
        val artist = TrackMetadataSanitizer.cleanArtist(
            metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        )
        val artwork: Bitmap? = runCatching {
            metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        }.getOrNull()

        val playPauseAction = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) getString(ru.rbarty.ymusence.R.string.library_notification_pause)
            else getString(ru.rbarty.ymusence.R.string.library_notification_play)

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText("R.MusEnce")
            .setLargeIcon(artwork)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setDeleteIntent(actionPendingIntent(ACTION_STOP, mediaController))
            .setContentIntent(mediaController.sessionActivity)
            .addAction(
                Notification.Action.Builder(
                    playPauseIcon,
                    playPauseLabel,
                    actionPendingIntent(playPauseAction, mediaController)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(ru.rbarty.ymusence.R.string.library_notification_stop),
                    actionPendingIntent(ACTION_STOP, mediaController)
                ).build()
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaController.sessionToken)
                    .setShowActionsInCompactView(0, 1)
            )
            .build()
    }

    private fun actionPendingIntent(action: String, mediaController: MediaController): PendingIntent {
        val intent = Intent(this, PersonalLibraryMediaNotificationService::class.java)
            .setAction(action)
            .putExtra(EXTRA_SESSION_TOKEN, mediaController.sessionToken)
        val requestCode = when (action) {
            ACTION_PLAY -> 1
            ACTION_PAUSE -> 2
            ACTION_TOGGLE -> 3
            else -> 4
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "R.MusEnce playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for music played from the personal media library"
                setShowBadge(false)
                setSound(null, null)
            }
        )
    }

    /**
     * Android calls this when the user removes the app task from Recents.
     * The media playback foreground service otherwise may outlive the UI task
     * and leave its MediaSession/notification visible in the system media panel.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { controller?.transportControls?.stop() }
        controller?.unregisterCallback(controllerCallback)
        controller = null
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        if (isForeground) stopForeground(STOP_FOREGROUND_REMOVE)
        isForeground = false
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        controller?.unregisterCallback(controllerCallback)
        controller = null
        if (isForeground) stopForeground(STOP_FOREGROUND_REMOVE)
        isForeground = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "personal_library_playback"
        private const val NOTIFICATION_ID = 4307
        private const val EXTRA_SESSION_TOKEN = "media_session_token"
        private const val ACTION_UPDATE = "ru.rbarty.ymusence.library.UPDATE"
        private const val ACTION_PLAY = "ru.rbarty.ymusence.library.PLAY"
        private const val ACTION_PAUSE = "ru.rbarty.ymusence.library.PAUSE"
        private const val ACTION_TOGGLE = "ru.rbarty.ymusence.library.TOGGLE"
        private const val ACTION_STOP = "ru.rbarty.ymusence.library.STOP"

        fun start(context: Context, token: MediaSession.Token) {
            val intent = Intent(context, PersonalLibraryMediaNotificationService::class.java)
                .setAction(ACTION_UPDATE)
                .putExtra(EXTRA_SESSION_TOKEN, token)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PersonalLibraryMediaNotificationService::class.java))
        }
    }
}
