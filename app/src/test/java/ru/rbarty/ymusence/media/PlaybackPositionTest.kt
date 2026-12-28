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


class PlaybackQueueCompletionTest {
    @Test
    fun stopsAtQueueEndWhenRepeatIsOff() {
        assertEquals(
            null,
            selectNextTrackAfterCompletion(
                listOf("newest", "middle", "oldest"),
                "newest",
                shuffle = false,
                repeatAll = false,
                shuffledTrackId = null
            )
        )
    }

    @Test
    fun wrapsOnlyWhenRepeatAllIsEnabled() {
        assertEquals(
            "oldest",
            selectNextTrackAfterCompletion(
                listOf("newest", "middle", "oldest"),
                "newest",
                shuffle = false,
                repeatAll = true,
                shuffledTrackId = null
            )
        )
    }

    @Test
    fun advancesNormallyBeforeQueueEnd() {
        assertEquals(
            "newest",
            selectNextTrackAfterCompletion(
                listOf("newest", "middle", "oldest"),
                "middle",
                shuffle = false,
                repeatAll = false,
                shuffledTrackId = null
            )
        )
    }

    @Test
    fun shuffleStopsWhenNoUnplayedTrackRemainsAndRepeatIsOff() {
        assertEquals(
            null,
            selectNextTrackAfterCompletion(
                listOf("only"),
                "only",
                shuffle = true,
                repeatAll = false,
                shuffledTrackId = null
            )
        )
    }

    @Test
    fun shuffleUsesOnlyAValidDifferentTrack() {
        assertEquals(
            "middle",
            selectNextTrackAfterCompletion(
                listOf("newest", "middle", "oldest"),
                "newest",
                shuffle = true,
                repeatAll = false,
                shuffledTrackId = "middle"
            )
        )
    }

    @Test
    fun repeatAllWithSingleTrackRepeatsThatTrackInShuffleMode() {
        assertEquals(
            "only",
            selectNextTrackAfterCompletion(
                listOf("only"),
                "only",
                shuffle = true,
                repeatAll = true,
                shuffledTrackId = null
            )
        )
    }

    @Test
    fun missingCurrentTrackDoesNotRestartAnUnrelatedQueue() {
        assertEquals(
            null,
            selectNextTrackAfterCompletion(
                listOf("newest", "middle"),
                "deleted",
                shuffle = false,
                repeatAll = true,
                shuffledTrackId = null
            )
        )
    }
}


class ListeningDeltaTest {
    @Test
    fun usesMediaPositionWhenCallbacksAreDelayed() {
        assertEquals(
            25_000L,
            estimateListeningDeltaMs(26_000L, 10_000L, 35_000L, true)
        )
    }

    @Test
    fun neverCountsMoreTimeThanActuallyElapsed() {
        assertEquals(
            2_000L,
            estimateListeningDeltaMs(2_000L, 10_000L, 90_000L, true)
        )
    }

    @Test
    fun fallsBackToSmallBoundForTrackChangesAndBackwardSeeks() {
        assertEquals(3_000L, estimateListeningDeltaMs(20_000L, 10_000L, 0L, false))
        assertEquals(3_000L, estimateListeningDeltaMs(20_000L, 10_000L, 5_000L, true))
    }

    @Test
    fun handlesZeroAndNegativeClockDeltas() {
        assertEquals(0L, estimateListeningDeltaMs(-5L, 0L, 1_000L, true))
        assertEquals(0L, estimateListeningDeltaMs(0L, 0L, 1_000L, true))
    }
}
