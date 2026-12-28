package ru.rbarty.ymusence.media

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningStreakTest {
    private val today = LocalDate.of(2026, 12, 28)

    @Test
    fun countsConsecutiveActiveDaysAndBestStreak() {
        val result = calculateListeningStreak(
            listOf(
                DayStat("2026-12-25", 300_000L, 1),
                DayStat("2026-12-26", 420_000L, 2),
                DayStat("2026-12-27", 360_000L, 1),
                DayStat("2026-12-28", 310_000L, 1)
            ),
            today
        )
        assertEquals(4, result.currentDays)
        assertEquals(4, result.bestDays)
        assertEquals(4, result.activeDays)
        assertEquals(listOf(false, false, false, true, true, true, true), result.recentDays)
    }

    @Test
    fun yesterdayKeepsCurrentStreakAliveUntilTodayEnds() {
        val result = calculateListeningStreak(
            listOf(DayStat("2026-12-27", 300_000L, 1)),
            today
        )
        assertEquals(1, result.currentDays)
    }

    @Test
    fun dayBelowThresholdDoesNotCountAndBreaksStreak() {
        val result = calculateListeningStreak(
            listOf(
                DayStat("2026-12-24", 600_000L, 2),
                DayStat("2026-12-25", 299_999L, 1),
                DayStat("2026-12-26", 600_000L, 2)
            ),
            today
        )
        assertEquals(0, result.currentDays)
        assertEquals(1, result.bestDays)
        assertEquals(2, result.activeDays)
    }
}
