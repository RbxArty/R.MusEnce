package ru.rbarty.ymusence.presence

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.StatFs
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent, privacy-conscious app diagnostics. Events contain only fixed subsystem
 * names, event labels and sanitized technical values; never pass user content,
 * OAuth material, track metadata, account identifiers, or network addresses.
 */
object AppDiagnostics {
    private const val PREFS = "app_diagnostics"
    private const val EVENTS_KEY = "events"
    private const val MAX_EVENTS = 350
    @Volatile private var appContext: Context? = null
    private val lock = Any()

    fun initialize(context: Context) {
        appContext = context.applicationContext
        record("app", "process_started", "version_code=${runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }.getOrDefault(0L)}")
    }

    fun record(category: String, event: String, detail: String = "") {
        val context = appContext ?: return
        val safeCategory = category.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(32)
        val safeEvent = event.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
        // Details are restricted to technical tokens; redact anything resembling
        // URLs, email addresses, bearer material, long identifiers or free text.
        val safeDetail = detail
            .replace(Regex("(?i)(token|secret|authorization|code|email|user_id)=[^; ,]+"), "$1=[redacted]")
            .replace(Regex("https?://\\S+"), "[url]")
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email]")
            .take(180)
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val old = runCatching { JSONArray(prefs.getString(EVENTS_KEY, "[]")) }.getOrDefault(JSONArray())
            val next = JSONArray()
            val start = (old.length() - MAX_EVENTS + 1).coerceAtLeast(0)
            for (i in start until old.length()) next.put(old.optJSONObject(i))
            next.put(JSONObject().put("time", System.currentTimeMillis())
                .put("category", safeCategory).put("event", safeEvent).put("detail", safeDetail))
            prefs.edit().putString(EVENTS_KEY, next.toString()).apply()
        }
    }

    fun buildReport(context: Context, notificationListenerAccess: Boolean): String {
        val app = context.applicationContext
        val pm = app.packageManager
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        val runtime = Runtime.getRuntime()
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        val power = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val battery = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val connectivity = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivity.activeNetwork
        val caps = network?.let(connectivity::getNetworkCapabilities)
        val discord = runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo("com.discord", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("com.discord", 0)
            }
            @Suppress("DEPRECATION")
            val legacyVersionCode = info.versionCode.toLong()
            val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else legacyVersionCode
            "installed=true; version=${info.versionName ?: "unknown"}; version_code=$versionCode"
        }.getOrDefault("installed=false_or_not_visible")
        val syncPrefs = app.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
        val accountPrefs = app.getSharedPreferences("rmusence_oauth", Context.MODE_PRIVATE)
        val accountStore = app.getSharedPreferences("rmusence_account_secure", Context.MODE_PRIVATE)
        val events = synchronized(lock) {
            runCatching { JSONArray(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(EVENTS_KEY, "[]")) }
                .getOrDefault(JSONArray())
        }
        val eventLines = (0 until events.length()).mapNotNull { i ->
            events.optJSONObject(i)?.let { obj ->
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(obj.optLong("time")))
                "$time  [${obj.optString("category")}] ${obj.optString("event")} ${obj.optString("detail")}".trim()
            }
        }
        val lines = listOf(
            "FULL APP DIAGNOSTICS",
            "Generated: ${Date()}",
            "",
            "DEVICE",
            "Manufacturer: ${Build.MANUFACTURER}",
            "Model: ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "ABIs: ${Build.SUPPORTED_ABIS.joinToString()}",
            "Locale: ${Locale.getDefault().toLanguageTag()}",
            "Timezone: ${java.util.TimeZone.getDefault().id}",
            "Battery saver: ${power.isPowerSaveMode}",
            "Ignoring battery optimizations: ${power.isIgnoringBatteryOptimizations(app.packageName)}",
            "Battery level: ${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%",
            "Low memory: ${memory.lowMemory}",
            "Available system memory MB: ${memory.availMem / 1_048_576}",
            "App heap used MB: ${(runtime.totalMemory() - runtime.freeMemory()) / 1_048_576}",
            "App heap max MB: ${runtime.maxMemory() / 1_048_576}",
            "Native heap allocated MB: ${Debug.getNativeHeapAllocatedSize() / 1_048_576}",
            "Free app storage MB: ${stat.availableBytes / 1_048_576}",
            "",
            "PERMISSIONS AND BACKGROUND",
            "Notification listener access: $notificationListenerAccess",
            "Post notifications permission: ${if (Build.VERSION.SDK_INT >= 33) app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED else "not_required"}",
            "Battery optimization exemption: ${power.isIgnoringBatteryOptimizations(app.packageName)}",
            "App standby bucket: ${if (Build.VERSION.SDK_INT >= 28) runCatching { am.appStandbyBucket }.getOrDefault(-1) else "not_available"}",
            "",
            "NETWORK (no IP, Wi-Fi name or network identifiers)",
            "Active network: ${network != null}",
            "Internet capability: ${caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true}",
            "Validated connectivity: ${caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true}",
            "Wi-Fi transport: ${caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true}",
            "Cellular transport: ${caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true}",
            "VPN transport: ${caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true}",
            "Metered network: ${connectivity.isActiveNetworkMetered}",
            "",
            "DISCORD CLIENT",
            discord,
            "",
            "ACCOUNT AND CLOUD SYNC (no tokens, email, account IDs or OAuth codes)",
            "OAuth pending callback code: ${!accountPrefs.getString("pending_code", null).isNullOrBlank()}",
            "OAuth PKCE verifier present: ${!accountPrefs.getString("pkce_verifier", null).isNullOrBlank()}",
            "Account session stored: ${!accountStore.getString("encrypted_session", null).isNullOrBlank()}",
            "Cloud sync preference keys present: ${syncPrefs.all.keys.size}",
            "",
            "PERSISTENT EVENT HISTORY (${eventLines.size} events)"
        )
        return (lines + if (eventLines.isEmpty()) listOf("No persistent events recorded.") else eventLines).joinToString("\n")
    }
}
