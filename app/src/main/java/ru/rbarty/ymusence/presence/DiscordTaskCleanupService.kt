package ru.rbarty.ymusence.presence

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * A started, non-foreground service used only to receive Android's task-removed
 * callback. Android does not expose an equivalent reliable callback on Activity.
 */
class DiscordTaskCleanupService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        START_NOT_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        DiscordPresenceRuntime.onAppTaskRemoved()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
