package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineMusicSearchTest {
    @Test
    fun normalizesRussianYoAndPunctuation() {
        assertEquals("пожалуйста только не домой", normalizeSearch("Пожалуйста, только не домой"))
        assertEquals("еще один день", normalizeSearch("Ещё — один день"))
    }

    @Test
    fun matchesTitlePrefixesAcrossRussianWords() {
        assertTrue(musicSearchFieldScore("Пожалуйста, только не домой", "пожалуйста только не дом") > 0)
    }

    @Test
    fun rejectsSingleCoincidentalWordInLongQuery() {
        assertEquals(0, musicSearchFieldScore("Домой", "пожалуйста только не домой"))
    }

    @Test
    fun separatedArtistAndTitleMustBothMatchFully() {
        assertTrue(musicSearchPairScore("Miracle Musical", "Labyrinth", "Miracle Musical", "Labyrinth") > 0)
        assertEquals(0, musicSearchPairScore("Miracle Musical", "Various Artists", "Miracle Musical", "Labyrinth"))
        assertEquals(0, musicSearchPairScore("Miracle Song", "Labyrinth", "Miracle Musical", "Labyrinth"))
    }

    @Test
    fun pcmAnalyzerProducesVisibleBandsForMusicSignal() {
        val sampleRate = 44_100
        val samples = 4_096
        val pcm = java.nio.ByteBuffer.allocate(samples * 2)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(samples) { index ->
            val value = (kotlin.math.sin(2.0 * Math.PI * 440.0 * index / sampleRate) * 0.8 * 32767.0).toInt()
            pcm.putShort(value.toShort())
        }
        pcm.flip()
        var analyzed: List<Float>? = null
        FrequencyAnalyzer().feed(pcm, channels = 1, rate = sampleRate, floatPcm = false) { positionUs, levels ->
            assertTrue(positionUs in 0L..(samples * 1000000L / sampleRate))
            analyzed = levels
        }

        val levels = requireNotNull(analyzed)
        assertEquals(32, levels.size)
        assertTrue("A 440 Hz signal should produce visible spectrum energy", levels.maxOrNull()!! > 0.75f)
        assertTrue(levels.all { it in 0.035f..0.95f })
    }

    @Test
    fun prefersExactFieldMatch() {
        assertTrue(musicSearchFieldScore("Labyrinth", "Labyrinth") >
            musicSearchFieldScore("The Labyrinth Song", "Labyrinth"))
    }
}
