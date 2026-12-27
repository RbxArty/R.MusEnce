package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMetadataSanitizerTest {
    @Test
    fun removesBracketedDownloadSiteFromTitle() {
        assertEquals(
            "Catastrophes Before the Calamity",
            TrackMetadataSanitizer.cleanTitle("Catastrophes Before the Calamity[mp3uk.net]")
        )
    }

    @Test
    fun removesBracketedDownloadSiteWithSpacing() {
        assertEquals(
            "Track Name",
            TrackMetadataSanitizer.cleanTitle("Track Name [www.example.com]")
        )
    }

    @Test
    fun removesDomainEvenWhenOtherTagsFollowIt() {
        assertEquals(
            "Track Name (HQ)",
            TrackMetadataSanitizer.cleanTitle("Track Name [mp3uk.net] (HQ)")
        )
    }

    @Test
    fun removesDomainEmbeddedBetweenTitleParts() {
        assertEquals(
            "Track Name Remix",
            TrackMetadataSanitizer.cleanTitle("Track Name mp3uk.net Remix")
        )
    }

    @Test
    fun neverTreatsDomainAsArtist() {
        assertEquals("", TrackMetadataSanitizer.cleanArtist("mp3uk.net"))
        assertEquals("", TrackMetadataSanitizer.cleanArtist("https://www.example.com/file"))
    }

    @Test
    fun preservesRealArtistAndTrackText() {
        assertEquals("Artist Name", TrackMetadataSanitizer.cleanArtist("Artist Name"))
        assertEquals("Track - Live Version", TrackMetadataSanitizer.cleanTitle("Track - Live Version"))
    }
}
