package ru.rbarty.ymusence.desktop

import ru.rbarty.ymusence.shared.PresenceTrack
import java.util.concurrent.TimeUnit

/**
 * Native desktop media adapters:
 * - Windows: Global System Media Transport Controls (SMTC), which aggregates
 *   supported players and exposes the current system media session.
 * - Linux: MPRIS through playerctl, supporting Spotify, browsers and other
 *   players that publish a standard media session.
 */
class DesktopMediaMonitor {
    private val windows = System.getProperty("os.name").startsWith("Windows", true)

    fun poll(): PresenceTrack? = if (windows) pollWindows() else pollLinux()

    private fun pollLinux(): PresenceTrack? {
        val players = runCommand(listOf("playerctl", "-l"), timeoutSeconds = 3)
            ?.lineSequence()?.map(String::trim)?.filter(String::isNotBlank)?.toList()
            ?: return null

        val candidates = players.mapNotNull { player ->
            val output = runCommand(
                listOf(
                    "playerctl", "--player", player, "metadata", "--format",
                    "{{status}}\t{{title}}\t{{artist}}\t{{album}}\t{{mpris:length}}\t{{position}}\t{{xesam:url}}\t{{mpris:artUrl}}"
                ),
                timeoutSeconds = 2
            ) ?: return@mapNotNull null
            val fields = output.trim().split('\t')
            if (fields.size < 8) return@mapNotNull null
            val title = fields[1].trim()
            val playbackStatus = fields[0].trim()
            if (title.isBlank() || !(playbackStatus.equals("Playing", true) || playbackStatus.equals("Paused", true))) return@mapNotNull null
            val durationMs = fields[4].toLongOrNull()?.div(1_000L) ?: 0L
            val positionMs = fields[5].toDoubleOrNull()?.let { (it * 1_000.0).toLong() } ?: 0L
            val status = playbackStatus.equals("Playing", true)
            PresenceTrack(
                title = title,
                artist = fields[2].trim(),
                album = fields[3].trim(),
                packageName = player,
                sourceAppName = displayName(player),
                isPlaying = status,
                positionMs = positionMs,
                durationMs = durationMs,
                mediaUrl = fields[6].takeIf { it.startsWith("https://", true) },
                artworkUrl = fields[7].takeIf { it.startsWith("https://", true) }
            )
        }
        return candidates.firstOrNull { it.isPlaying } ?: candidates.firstOrNull()
    }

    private fun pollWindows(): PresenceTrack? {
        val script = """
            ${' = 'Stop'
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $methods = [System.WindowsRuntimeSystemExtensions].GetMethods()
            $asTask = $methods | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }ErrorActionPreference = 'Stop'
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            ${' = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $methods = [System.WindowsRuntimeSystemExtensions].GetMethods()
            $asTask = $methods | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            ${' = [System.WindowsRuntimeSystemExtensions].GetMethods()
            $asTask = $methods | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }methods = [System.WindowsRuntimeSystemExtensions].GetMethods()
            ${' = $methods | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }asTask = ${' | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }methods | Where-Object { ${'.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }_.Name -eq 'AsTask' -and ${'.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }_.IsGenericMethod -and ${'.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }_.GetParameters().Count -eq 1 -and ${'.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await($operation, $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
            function Await(${', $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }operation, ${') {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }type) {
                ${' = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }task = ${'.MakeGenericMethod($type).Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }asTask.MakeGenericMethod(${').Invoke($null, @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }type).Invoke(${', @($operation))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }null, @(${'))
                if (-not $task.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }operation))
                if (-not ${'.Wait(5000)) { throw 'Windows media request timed out' }
                return $task.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }task.Wait(5000)) { throw 'Windows media request timed out' }
                return ${'.Result
            }
            $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }task.Result
            }
            ${' = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            $manager = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
            ${' = Await ($managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }manager = Await (${'::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            $sessions = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }managerType::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
            ${' = $manager.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }sessions = ${'.GetSessions()
            $session = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }manager.GetSessions()
            ${' = $manager.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session = ${'.GetCurrentSession()
            if (-not $session) { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }manager.GetCurrentSession()
            if (-not ${') { $session = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session) { ${' = $sessions | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session = ${' | Select-Object -First 1 }
            if (-not $session) { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }sessions | Select-Object -First 1 }
            if (-not ${') { exit 0 }
            $properties = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session) { exit 0 }
            ${' = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }properties = Await (${'.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $playback = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            ${' = $session.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }playback = ${'.GetPlaybackInfo()
            $timeline = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session.GetPlaybackInfo()
            ${' = $session.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }timeline = ${'.GetTimelineProperties()
            $duration = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session.GetTimelineProperties()
            ${' = [long]([TimeSpan]$timeline.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }duration = [long]([TimeSpan]${'.EndTime - [TimeSpan]$timeline.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }timeline.EndTime - [TimeSpan]${'.StartTime).TotalMilliseconds
            $position = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }timeline.StartTime).TotalMilliseconds
            ${' = [long]([TimeSpan]$timeline.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }position = [long]([TimeSpan]${'.Position).TotalMilliseconds
            @{
                title = $properties.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }timeline.Position).TotalMilliseconds
            @{
                title = ${'.Title
                artist = $properties.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }properties.Title
                artist = ${'.Artist
                album = $properties.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }properties.Artist
                album = ${'.AlbumTitle
                app = $session.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }properties.AlbumTitle
                app = ${'.SourceAppUserModelId
                status = $playback.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }session.SourceAppUserModelId
                status = ${'.PlaybackStatus.ToString()
                duration = $duration
                position = $position
            } | ConvertTo-Json -Compress
        }playback.PlaybackStatus.ToString()
                duration = ${'
                position = $position
            } | ConvertTo-Json -Compress
        }duration
                position = ${'
            } | ConvertTo-Json -Compress
        }position
            } | ConvertTo-Json -Compress
        """.trimIndent()
        val output = runCommand(listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script), 7)
            ?: return null
        val title = jsonString(output, "title").orEmpty().trim()
        if (title.isBlank()) return null
        val app = jsonString(output, "app").orEmpty()
        val playbackStatus = jsonString(output, "status").orEmpty()
        if (!(playbackStatus.equals("Playing", true) || playbackStatus.equals("Paused", true))) return null
        return PresenceTrack(
            title = title,
            artist = jsonString(output, "artist").orEmpty(),
            album = jsonString(output, "album").orEmpty(),
            packageName = app,
            sourceAppName = displayName(app),
            isPlaying = playbackStatus.equals("Playing", true),
            positionMs = jsonNumber(output, "position"),
            durationMs = jsonNumber(output, "duration")
        )
    }

    private fun runCommand(command: List<String>, timeoutSeconds: Long): String? = try {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            null
        } else if (process.exitValue() == 0) {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else null
    } catch (_: Exception) {
        null
    }

    private fun jsonString(json: String, key: String): String? {
        val match = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(json) ?: return null
        return match.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }

    private fun jsonNumber(json: String, key: String): Long =
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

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
            .replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
            .replace('-', ' ').replace('_', ' ').trim()
        return value.ifBlank { "Desktop player" }.take(64)
    }
}
