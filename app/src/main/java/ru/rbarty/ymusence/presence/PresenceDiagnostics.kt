package ru.rbarty.ymusence.presence

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-app Rich Presence diagnostic buffer. Never stores track titles or artist names. */
object PresenceDiagnostics {
    private const val MAX_ENTRIES = 160
    private val entries = ArrayDeque<String>()
    private val lock = Any()

    fun record(message: String) = synchronized(lock) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val safeMessage = message
            .replace(Regex("(?i)(bearer\\s+)[^\\s,;]+"), "$1[redacted]")
            .replace(Regex("(?i)(access_token|refresh_token|authorization|secret|password)\\s*[:=]\\s*[^\\s,;]+"), "$1=[redacted]")
            .replace(Regex("https?://\\S+"), "[url]")
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email]")
            .take(240)
        entries.addLast("${timestamp}  ${safeMessage}")
        // Keep detailed presence events in the bounded in-memory report only. The
        // persistent journal stores a non-identifying marker, never raw event text.
        AppDiagnostics.record("presence", "runtime_event", "buffered=true")
        while (entries.size > MAX_ENTRIES) entries.removeFirst()
    }

    fun createReport(
        appVersion: String,
        versionCode: Int,
        packageName: String,
        sdkAvailable: Boolean,
        presenceEnabled: Boolean,
        hasTrack: Boolean,
        isPlaying: Boolean,
        sourcePackage: String,
        lastError: String,
        nativeSdkResult: String = "",
        runtimeState: String = "",
        environmentInfo: String = ""
    ): String {
        val recentEntries = synchronized(lock) { entries.toList() }.map(::sanitize)
        val header = listOf(
            "R.MusEnce Rich Presence diagnostics",
            "Generated: ${Date()}",
            "App version: ${appVersion} (${versionCode})",
            "Package: ${packageName}",
            "Discord Social SDK packaged: ${sdkAvailable}",
            "Rich Presence enabled: ${presenceEnabled}",
            "Active media session: ${hasTrack}",
            "Media playing: ${isPlaying}",
            "Source package: ${sanitize(sourcePackage).ifBlank { "unknown" }}",
            "Last bridge error: ${sanitize(lastError).ifBlank { "none" }}",
            "Last native SDK result: ${sanitize(nativeSdkResult).ifBlank { "unavailable" }}",
            "Runtime state:",
            sanitize(runtimeState).ifBlank { "unavailable" },
            "",
            "Device and Android environment:",
            sanitize(environmentInfo).ifBlank { "unavailable" },
            "",
            "Recent diagnostic events:"
        )
        return (header + if (recentEntries.isEmpty()) listOf("No diagnostic events recorded in this process.") else recentEntries)
            .joinToString("\n")
    }
    private fun sanitize(value: String): String = value
        .replace(Regex("(?i)(bearer\\\\s+)[^\\\\s,;]+"), "$1[redacted]")
        .replace(Regex("(?i)(access_token|refresh_token|authorization|secret|password|client_secret)\\\\s*[:=]\\\\s*[^\\\\s,;]+"), "$1=[redacted]")
        .replace(Regex("https?://\\\\S+"), "[url]")
        .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\\\.[A-Za-z]{2,}"), "[email]")
        .take(500)

}
