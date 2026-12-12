package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPositionTest {
    @Test
    fun advancesPositionWhilePlaying() {
        assertEquals(
            15_000L,
            estimatePlaybackPositionMs(10_000L, 2_000L, 7_000L, 1f, true)
        )
    }

    @Test
    fun respectsPlaybackSpeed() {
        assertEquals(
            13_000L,
            estimatePlaybackPositionMs(10_000L, 2_000L, 6_000L, 0.75f, true)
        )
    }

    @Test
    fun doesNotAdvanceWhenPaused() {
        assertEquals(
            10_000L,
            estimatePlaybackPositionMs(10_000L, 2_000L, 7_000L, 1f, false)
        )
    }

    @Test
    fun ignoresClockMovingBeforeLastUpdate() {
        assertEquals(
            10_000L,
            estimatePlaybackPositionMs(10_000L, 7_000L, 2_000L, 1f, true)
        )
    }

    @Test
    fun clampsNegativeInputsAndInvalidSpeed() {
        assertEquals(0L, estimatePlaybackPositionMs(-5L, 1_000L, 4_000L, Float.NaN, true))
    }

    @Test
    fun saturatesInsteadOfOverflowing() {
        assertEquals(
            Long.MAX_VALUE,
            estimatePlaybackPositionMs(Long.MAX_VALUE - 5L, 1L, Long.MAX_VALUE, 2f, true)
        )
    }
}
