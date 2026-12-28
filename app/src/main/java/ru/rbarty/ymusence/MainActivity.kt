package ru.rbarty.ymusence

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.rbarty.ymusence.shared.SupabaseAccountClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.ui.YMusenceApp
import ru.rbarty.ymusence.presence.AppDiagnostics
import ru.rbarty.ymusence.media.ListeningStatsStore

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
        if (BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) {
            runCatching {
                startService(Intent(this, ru.rbarty.ymusence.presence.DiscordTaskCleanupService::class.java))
            }
        }
        refreshListenerAccess()
        setContent {
            var appVisible by remember { mutableStateOf(false) }
            var offlinePrompt by remember { mutableStateOf(false) }
            var retryToken by remember { mutableStateOf(0) }
            var startupStatus by remember { mutableStateOf(getString(R.string.ui_startup_local)) }

            // Local stores are initialized before Compose. Verify the actual cloud
            // endpoint separately; Android's network flag alone is not enough.
            LaunchedEffect(retryToken) {
                // The app remains usable immediately; network probing is diagnostic only.
                offlinePrompt = false
                startupStatus = getString(R.string.ui_startup_local)
                val startedAt = android.os.SystemClock.elapsedRealtime()
                delay(500L)

                startupStatus = getString(R.string.ui_startup_network)
                val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = connectivity.activeNetwork
                val capabilities = network?.let(connectivity::getNetworkCapabilities)
                val hasInternetCapability = capabilities?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                ) == true
                val internetValidated = capabilities?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                ) == true

                // Cloud health is diagnostic only: a temporary Supabase/Auth
                // outage must never be interpreted as "Wi-Fi disconnected".
                val downstreamKbps = capabilities?.linkDownstreamBandwidthKbps ?: 0
                val upstreamKbps = capabilities?.linkUpstreamBandwidthKbps ?: 0
                val bandwidthLooksWeak =
                    (downstreamKbps > 0 && downstreamKbps < 1_000) ||
                        (upstreamKbps > 0 && upstreamKbps < 256)

                startupStatus = getString(R.string.ui_startup_services)
                val probeStartedAt = android.os.SystemClock.elapsedRealtime()
                val cloudAvailable = if (hasInternetCapability) {
                    withContext(Dispatchers.IO) {
                        SupabaseAccountClient(connectTimeoutMs = 3_500, readTimeoutMs = 3_500)
                            .checkServiceAvailability()
                    }
                } else false
                val probeDurationMs = android.os.SystemClock.elapsedRealtime() - probeStartedAt
                val probeLooksSlow = cloudAvailable && probeDurationMs >= 2_500L

                val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
                if (elapsed < 900L) delay(900L - elapsed)

                // Offer offline mode for absent/unvalidated connectivity, very
                // low estimated bandwidth, or a slow/unreachable cloud probe.
                // This is a choice, not a hard block: users can continue online.
                val connectionLooksUnreliable =
                    !hasInternetCapability || !internetValidated ||
                        bandwidthLooksWeak || !cloudAvailable || probeLooksSlow

                if (connectionLooksUnreliable) {
                    startupStatus = when {
                        !hasInternetCapability -> getString(R.string.ui_startup_no_network)
                        !internetValidated -> getString(R.string.ui_startup_unvalidated)
                        bandwidthLooksWeak || probeLooksSlow -> getString(R.string.ui_startup_weak)
                        else -> getString(R.string.ui_startup_unavailable)
                    }
                    offlinePrompt = true
                } else {
                    startupStatus = getString(R.string.ui_startup_ready)
                    appVisible = true
                }
            }

            Box(Modifier.fillMaxSize()) {
                YMusenceApp(
                    listenerAccess = listenerAccess,
                    authCallbackVersion = authCallbackVersion,
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
                if (!appVisible) {
                    StartupLoadingSurface(
                        offline = offlinePrompt,
                        status = startupStatus,
                        onContinueOffline = { appVisible = true },
                        onRetry = { retryToken++ }
                    )
                }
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
        val authPrefs = getSharedPreferences("rmusence_oauth", MODE_PRIVATE)
        if (!code.isNullOrBlank()) {
            authPrefs.edit()
                .remove("callback_error")
                .putString("pending_code", code)
                .commit()
            authCallbackVersion++
        } else {
            val error = data.getQueryParameter("error_description")
                ?: data.getQueryParameter("error")
                ?: "Google returned to R.MusEnce without an authorization code. Check the Supabase redirect and Google OAuth configuration."
            // A cancelled/new attempt must not retry a stale authorization code
            // left behind if the process died during a previous exchange.
            authPrefs.edit()
                .remove("pending_code")
                .remove("pkce_verifier")
                .putString("callback_error", error)
                .commit()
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


@androidx.compose.runtime.Composable
private fun StartupLoadingSurface(
    offline: Boolean,
    status: String,
    onContinueOffline: () -> Unit,
    onRetry: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (offline) onContinueOffline() },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF07040F), Color(0xFF170A2B), Color(0xFF32104D))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    Modifier.size(82.dp).clip(RoundedCornerShape(25.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF9A35FF), Color(0xFFE000B8), Color(0xFFFF244D)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("R", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Black)
                }
                Text("R.MusEnce", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (offline) androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_startup_offline_title) else androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_startup_preparing),
                    color = Color(0xFFD8C9EA),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                if (!offline) {
                    CircularProgressIndicator(
                        color = Color(0xFFC58AFF),
                        trackColor = Color.White.copy(alpha = .14f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        status,
                        color = Color(0xFFB9A6D0),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_startup_offline_body),
                        color = Color(0xFFB9A6D0),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onContinueOffline,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF842BFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_startup_offline_continue), color = Color.White) }
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = .10f)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_startup_retry), color = Color.White) }
                }
            }
        }
    }
}
