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
        entries.addLast("${timestamp}  ${message}")
        AppDiagnostics.record("presence", "runtime_event", message)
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
        val recentEntries = synchronized(lock) { entries.toList() }
        val header = listOf(
            "R.MusEnce Rich Presence diagnostics",
            "Generated: ${Date()}",
            "App version: ${appVersion} (${versionCode})",
            "Package: ${packageName}",
            "Discord Social SDK packaged: ${sdkAvailable}",
            "Rich Presence enabled: ${presenceEnabled}",
            "Active media session: ${hasTrack}",
            "Media playing: ${isPlaying}",
            "Source package: ${sourcePackage.ifBlank { "unknown" }}",
            "Last bridge error: ${lastError.ifBlank { "none" }}",
            "Last native SDK result: ${nativeSdkResult.ifBlank { "unavailable" }}",
            "Runtime state:",
            runtimeState.ifBlank { "unavailable" },
            "",
            "Device and Android environment:",
            environmentInfo.ifBlank { "unavailable" },
            "",
            "Recent diagnostic events:"
        )
        return (header + if (recentEntries.isEmpty()) listOf("No diagnostic events recorded in this process.") else recentEntries)
            .joinToString("\n")
    }
}
