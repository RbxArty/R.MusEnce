package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
    @Test
    fun symbolsAndDigitsComeBeforeAlphabeticTitles() {
        assertEquals(0, libraryTitleSortGroup("#Track"))
        assertEquals(0, libraryTitleSortGroup("10,000 Days"))
        assertEquals(0, libraryTitleSortGroup("— Intro"))
    }

    @Test
    fun russianAlphabetComesBeforeOtherLetters() {
        assertEquals(1, libraryTitleSortGroup("Альбом"))
        assertEquals(1, libraryTitleSortGroup("Ёлка"))
        assertEquals(1, libraryTitleSortGroup("я"))
        assertEquals(2, libraryTitleSortGroup("Apple"))
        assertEquals(2, libraryTitleSortGroup("Їнший"))
    }
}
