package ru.rbarty.ymusence

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.rbarty.ymusence.ui.YMusenceApp
import ru.rbarty.ymusence.ui.theme.YMusenceTheme

class MainActivity : ComponentActivity() {
    private var listenerAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshListenerAccess()
        setContent {
            YMusenceTheme {
                YMusenceApp(
                    listenerAccess = listenerAccess,
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshListenerAccess()
    }

    private fun refreshListenerAccess() {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        listenerAccess = enabledListeners.contains(
            packageName + "/" + ru.rbarty.ymusence.media.MusicSessionListener::class.java.name
        )
    }
}
