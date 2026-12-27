package ru.rbarty.ymusence.presence

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Receives Android's task-removed callback so Rich Presence is cleared when
 * the user dismisses R.MusEnce from the recent-apps screen.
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
