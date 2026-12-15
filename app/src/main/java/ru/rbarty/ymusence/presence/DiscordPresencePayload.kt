package ru.rbarty.ymusence.presence

import ru.rbarty.ymusence.media.MusicTrack
import ru.rbarty.ymusence.shared.PresenceMapper
import ru.rbarty.ymusence.shared.PresencePayload
import ru.rbarty.ymusence.shared.PresenceTrack

/** Android adapter: native MediaSession data is converted to the shared model. */
typealias DiscordPresencePayload = PresencePayload

object DiscordPresenceMapper {
    fun fromTrack(track: MusicTrack, nowEpochSeconds: Long): DiscordPresencePayload? =
        PresenceMapper.fromTrack(
            PresenceTrack(
                title = track.title,
                artist = track.artist,
                album = track.album,
                packageName = track.packageName,
                sourceAppName = track.sourceAppName,
                isPlaying = track.isPlaying,
                isBuffering = track.isBuffering,
                positionMs = track.positionMs,
                durationMs = track.durationMs,
                artworkUrl = track.artworkUrl,
                mediaUrl = track.mediaUrl
            ),
            nowEpochSeconds
        )
}
