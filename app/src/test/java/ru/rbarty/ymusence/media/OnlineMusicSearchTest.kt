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
    fun prefersExactFieldMatch() {
        assertTrue(musicSearchFieldScore("Labyrinth", "Labyrinth") >
            musicSearchFieldScore("The Labyrinth Song", "Labyrinth"))
    }
}
