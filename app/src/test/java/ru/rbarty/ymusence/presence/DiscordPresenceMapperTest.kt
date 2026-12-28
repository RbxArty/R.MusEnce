package ru.rbarty.ymusence.presence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ru.rbarty.ymusence.media.MusicTrack

class DiscordPresenceMapperTest {
    @Test
    fun mapsTrackMetadataAndPlaybackWindow() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "  Night Drive  ", artist = "  Artist  ", isPlaying = true, positionMs = 30_000L, durationMs = 180_000L),
            nowEpochSeconds = 1_000L
        )

        assertNotNull(payload)
        assertEquals("Night Drive", payload!!.details)
        assertEquals("Artist", payload.state)
        assertEquals(970L, payload.startTimestampSeconds)
        assertEquals(1_150L, payload.endTimestampSeconds)
    }

    @Test
    fun pausedTrackDoesNotPublishPlaybackTimestamps() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", artist = "Artist", isPlaying = false, positionMs = 45_000L, durationMs = 200_000L),
            nowEpochSeconds = 1_000L
        )

        assertNotNull(payload)
        assertNull(payload!!.startTimestampSeconds)
        assertNull(payload.endTimestampSeconds)
    }

    @Test
    fun bufferingTrackIsNotReportedAsPausedOrPlaying() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", artist = "Artist", isPlaying = false, isBuffering = true, durationMs = 180_000L),
            1_000L
        )
        assertNotNull(payload)
        assertEquals("Buffering • Artist", payload!!.state)
        assertNull(payload.startTimestampSeconds)
        assertNull(payload.endTimestampSeconds)
    }

    @Test
    fun blankTitleIsNotPublishable() {
        assertNull(DiscordPresenceMapper.fromTrack(MusicTrack(title = "   "), 1_000L))
    }

    @Test
    fun clampsPositionToDuration() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", isPlaying = true, positionMs = 250_000L, durationMs = 200_000L),
            nowEpochSeconds = 1_000L
        )

        assertNotNull(payload)
        assertEquals(800L, payload!!.startTimestampSeconds)
        assertEquals(1_000L, payload.endTimestampSeconds)
    }
    @Test
    fun unknownDurationOmitsPlaybackTimestamps() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", isPlaying = true, positionMs = 12_000L, durationMs = 0L),
            nowEpochSeconds = 1_000L
        )

        assertNotNull(payload)
        assertNull(payload!!.startTimestampSeconds)
        assertNull(payload.endTimestampSeconds)
    }

    @Test
    fun trackButtonUsesOnlyTheActualTrackUrl() {
        val withUrl = DiscordPresenceMapper.fromTrack(
            MusicTrack(
                title = "Track",
                packageName = "ru.yandex.music",
                mediaUrl = "https://music.yandex.ru/album/123/track/456"
            ),
            1_000L
        )
        assertEquals("https://music.yandex.ru/album/123/track/456", withUrl!!.buttonUrl)

        val withoutTrackUrl = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", packageName = "ru.yandex.music"),
            1_000L
        )
        assertEquals("https://music.yandex.ru/", withoutTrackUrl!!.buttonUrl)

        val unknownService = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", packageName = "com.example.unknownplayer"),
            1_000L
        )
        assertNull(unknownService!!.buttonUrl)
    }


    @Test
    fun builtInPlayerButtonOpensRMusEnceWebsiteHome() {
        val release = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", packageName = "ru.rbarty.ymusence"),
            1_000L
        )
        val debug = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", packageName = "ru.rbarty.ymusence.debug"),
            1_000L
        )

        assertEquals("https://rbxarty.github.io/R.MusEnce/", release!!.buttonUrl)
        assertEquals("https://rbxarty.github.io/R.MusEnce/", debug!!.buttonUrl)
    }

    @Test
    fun rejectsUnsafeOrMalformedExternalUrls() {
        val javascriptUrl = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", mediaUrl = "javascript:alert(1)"),
            1_000L
        )
        assertNull(javascriptUrl!!.buttonUrl)

        val hostlessUrl = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", mediaUrl = "https:///missing-host"),
            1_000L
        )
        assertNull(hostlessUrl!!.buttonUrl)

        val nonHttpsArtwork = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", artworkUrl = "http://example.com/art.png"),
            1_000L
        )
        assertEquals(
            "https://raw.githubusercontent.com/RbxArty/R.MusEnce/diagnostics/discord-callback-telemetry/assets/rmusence-music-placeholder.png",
            nonHttpsArtwork!!.artworkUrl
        )
    }

    @Test
    fun metadataIsTrimmedAndBoundedToDiscordLimits() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(
                title = "  " + "T".repeat(200) + "  ",
                artist = "  " + "A".repeat(200) + "  ",
            ),
            1_000L
        )
        assertNotNull(payload)
        assertEquals(128, payload!!.details.length)
        assertEquals(128, payload.state.length)
    }

    @Test
    fun timestampArithmeticSaturatesInsteadOfOverflowing() {
        val payload = DiscordPresenceMapper.fromTrack(
            MusicTrack(title = "Track", isPlaying = true, durationMs = Long.MAX_VALUE),
            nowEpochSeconds = Long.MAX_VALUE
        )

        assertNotNull(payload)
        assertEquals(Long.MAX_VALUE, payload!!.startTimestampSeconds)
        assertEquals(Long.MAX_VALUE, payload.endTimestampSeconds)
    }

}
