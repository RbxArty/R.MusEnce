package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Test

class StatisticsAppNameTest {
    @Test
    fun mergesReleaseAndDebugPackageVariants() {
        assertEquals("R.MusEnce", canonicalStatisticsAppName("ru.rbarty.ymusence.release"))
        assertEquals("R.MusEnce", canonicalStatisticsAppName("ru.rbarty.ymusence.debug", "D.MusEnce"))
        assertEquals("R.MusEnce", canonicalStatisticsAppName("ru.rbxarty.y.musence.release"))
    }

    @Test
    fun mergesYandexMusicPackageAndLabelVariants() {
        assertEquals("Яндекс Музыка", canonicalStatisticsAppName("ru.yandex.music"))
        assertEquals("Яндекс Музыка", canonicalStatisticsAppName("ru.yandex.music.beta"))
        assertEquals("Яндекс Музыка", canonicalStatisticsAppName("music.unknown", "Яндекс Музыка Beta"))
        assertEquals("Яндекс Музыка", canonicalStatisticsAppName("music.unknown", "Yandex Music Beta"))
    }
}
