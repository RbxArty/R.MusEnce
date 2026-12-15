package ru.rbarty.ymusence.presence

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-app Rich Presence diagnostic buffer. Never stores track titles or artist names. */
object PresenceDiagnostics {
    private const val MAX_ENTRIES = 160
    private val entries = ArrayDeque<String>()

    @Synchronized
    fun record(message: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        entries.addLast("${timestamp}  ${message}")
        while (entries.size > MAX_ENTRIES) entries.removeFirst()
    }

    @Synchronized
    @Synchronized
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
        nativeSdkResult: String = ""
    ): String {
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
            "",
            "Recent diagnostic events:"
        )
        return (header + if (entries.isEmpty()) listOf("No diagnostic events recorded in this process.") else entries.toList())
            .joinToString("\n")
    }
}
