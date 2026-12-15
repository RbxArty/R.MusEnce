package ru.rbarty.ymusence.desktop

import ru.rbarty.ymusence.shared.PresenceTrack
import java.util.concurrent.TimeUnit

/** Reads the current native media session on Windows or Linux. */
class DesktopMediaMonitor {
    private val windows = System.getProperty("os.name").startsWith("Windows", true)

    fun poll(): PresenceTrack? = if (windows) pollWindows() else pollLinux()

    private fun pollLinux(): PresenceTrack? {
        val players = runCommand(listOf("playerctl", "-l"), 3)
            ?.lineSequence()?.map(String::trim)?.filter(String::isNotBlank)?.toList() ?: return null
        val candidates = players.mapNotNull { player ->
            val output = runCommand(
                listOf("playerctl", "--player", player, "metadata", "--format",
                    "{{status}}\t{{title}}\t{{artist}}\t{{album}}\t{{mpris:length}}\t{{position}}\t{{xesam:url}}\t{{mpris:artUrl}}"),
                2
            ) ?: return@mapNotNull null
            val fields = output.trim().split('\t')
            if (fields.size < 8) return@mapNotNull null
            val title = fields[1].trim()
            val status = fields[0].trim()
            if (title.isBlank() || !(status.equals("Playing", true) || status.equals("Paused", true))) return@mapNotNull null
            PresenceTrack(
                title = title,
                artist = fields[2].trim(),
                album = fields[3].trim(),
                packageName = player,
                sourceAppName = displayName(player),
                isPlaying = status.equals("Playing", true),
                durationMs = fields[4].toLongOrNull()?.div(1_000L) ?: 0L,
                positionMs = fields[5].toDoubleOrNull()?.let { (it * 1_000.0).toLong() } ?: 0L,
                mediaUrl = fields[6].takeIf { it.startsWith("https://", true) },
                artworkUrl = fields[7].takeIf { it.startsWith("https://", true) }
            )
        }
        return candidates.firstOrNull { it.isPlaying } ?: candidates.firstOrNull()
    }

    private fun pollWindows(): PresenceTrack? {
        val dollar = '$'
        val script = """
            ${dollar}ErrorActionPreference = 'Stop'
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            ${dollar}null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            ${dollar}methods = [System.WindowsRuntimeSystemExtensions].GetMethods()
            ${dollar}asTask = ${dollar}methods | Where-Object { ${dollar}_.Name -eq 'AsTask' -and ${dollar}_.IsGenericMethod -and ${dollar}_.GetParameters().Count -eq 1 -and ${dollar}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await(${dollar}operation, ${dollar}type) {
                ${dollar}task = ${dollar}asTask.MakeGenericMethod(${dollar}type).Invoke(${dollar}null, @(${dollar}operation))
                if (-not ${dollar}task.Wait(5000)) { throw 'Windows media request timed out' }
                return ${dollar}task.Result
            }
            ${dollar}managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            ${dollar}manager = Await (${dollar}managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            ${dollar}session = ${dollar}manager.GetCurrentSession()
            if (-not ${dollar}session) { ${dollar}session = ${dollar}manager.GetSessions() | Select-Object -First 1 }
            if (-not ${dollar}session) { exit 0 }
            ${dollar}properties = Await (${dollar}session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            ${dollar}playback = ${dollar}session.GetPlaybackInfo()
            ${dollar}timeline = ${dollar}session.GetTimelineProperties()
            ${dollar}duration = [long]([TimeSpan]${dollar}timeline.EndTime - [TimeSpan]${dollar}timeline.StartTime).TotalMilliseconds
            ${dollar}position = [long]([TimeSpan]${dollar}timeline.Position).TotalMilliseconds
            @{ title = ${dollar}properties.Title; artist = ${dollar}properties.Artist; album = ${dollar}properties.AlbumTitle; app = ${dollar}session.SourceAppUserModelId; status = ${dollar}playback.PlaybackStatus.ToString(); duration = ${dollar}duration; position = ${dollar}position } | ConvertTo-Json -Compress
        """.trimIndent()
        val output = runCommand(listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script), 7) ?: return null
        val title = jsonString(output, "title").orEmpty().trim()
        if (title.isBlank()) return null
        val status = jsonString(output, "status").orEmpty()
        if (!(status.equals("Playing", true) || status.equals("Paused", true))) return null
        val app = jsonString(output, "app").orEmpty()
        return PresenceTrack(
            title = title,
            artist = jsonString(output, "artist").orEmpty(),
            album = jsonString(output, "album").orEmpty(),
            packageName = app,
            sourceAppName = displayName(app),
            isPlaying = status.equals("Playing", true),
            positionMs = jsonNumber(output, "position"),
            durationMs = jsonNumber(output, "duration")
        )
    }

    private fun runCommand(command: List<String>, timeoutSeconds: Long): String? = try {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else if (process.exitValue() == 0) {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else null
    } catch (_: Exception) { null }

    private fun jsonString(json: String, key: String): String? {
        val match = Regex("\"${'$'}key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(json) ?: return null
        return match.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }

    private fun jsonNumber(json: String, key: String): Long =
        Regex("\"${'$'}key\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    private fun displayName(id: String): String {
        val normalized = id.lowercase()
        val known = when {
            "spotify" in normalized -> "Spotify"
            "firefox" in normalized -> "Firefox"
            "chrom" in normalized -> "Chrome"
            "brave" in normalized -> "Brave"
            "vivaldi" in normalized -> "Vivaldi"
            "opera" in normalized -> "Opera"
            "vlc" in normalized -> "VLC"
            "mpv" in normalized -> "mpv"
            "rhythmbox" in normalized -> "Rhythmbox"
            "lollypop" in normalized -> "Lollypop"
            "amberol" in normalized -> "Amberol"
            "tidal" in normalized -> "TIDAL"
            "deezer" in normalized -> "Deezer"
            "youtube" in normalized -> "YouTube"
            else -> null
        }
        if (known != null) return known
        val value = id.substringAfterLast('!').substringAfterLast('.')
            .replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").replace('-', ' ').replace('_', ' ').trim()
        return value.ifBlank { "Desktop player" }.take(64)
    }
}
