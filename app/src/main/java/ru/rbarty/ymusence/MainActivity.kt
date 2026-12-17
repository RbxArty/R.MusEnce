package ru.rbarty.ymusence

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.ui.YMusenceApp
import ru.rbarty.ymusence.presence.AppDiagnostics
import ru.rbarty.ymusence.media.ListeningStatsStore
import ru.rbarty.ymusence.ui.theme.YMusenceTheme

class MainActivity : ComponentActivity() {
    private var listenerAccess by mutableStateOf(false)
    private var authCallbackVersion by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureAuthCallback(intent)
        AppDiagnostics.initialize(applicationContext)
        AppDiagnostics.record("lifecycle", "activity_created", "saved_state=${savedInstanceState != null}")
        ListeningStatsStore.initialize(applicationContext)
        initializeDiscordSocialSdk()
        refreshListenerAccess()
        setContent {
            YMusenceTheme {
                YMusenceApp(
                    listenerAccess = listenerAccess,
                    authCallbackVersion = authCallbackVersion,
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            }
        }
    }


    /**
     * Discord's Android SDK requires the host Activity to be registered during
     * Activity creation, before native client calls are made.
     */
    private fun initializeDiscordSocialSdk() {
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) return
        runCatching {
            val initializer = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            initializer.getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureAuthCallback(intent)
    }

    private fun captureAuthCallback(source: Intent?) {
        val data = source?.data ?: return
        if (data.scheme != "rmusence" || data.host != "auth" || data.path != "/callback") return
        val code = data.getQueryParameter("code")
        if (!code.isNullOrBlank()) {
            getSharedPreferences("rmusence_oauth", MODE_PRIVATE).edit().putString("pending_code", code).commit()
            authCallbackVersion++
        } else {
            val error = data.getQueryParameter("error_description")
                ?: data.getQueryParameter("error")
                ?: "Google returned to R.MusEnce without an authorization code. Check the Supabase redirect and Google OAuth configuration."
            getSharedPreferences("rmusence_oauth", MODE_PRIVATE).edit()
                .putString("callback_error", error).commit()
            authCallbackVersion++
        }
    }

    override fun onStart() { super.onStart(); AppDiagnostics.record("lifecycle", "activity_started") }

    override fun onResume() {
        super.onResume()
        AppDiagnostics.record("lifecycle", "activity_resumed")
        refreshListenerAccess()
    }

    override fun onPause() { AppDiagnostics.record("lifecycle", "activity_paused"); super.onPause() }
    override fun onStop() { AppDiagnostics.record("lifecycle", "activity_stopped"); super.onStop() }
    override fun onDestroy() { AppDiagnostics.record("lifecycle", "activity_destroyed", "changing_configurations=$isChangingConfigurations"); super.onDestroy() }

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
