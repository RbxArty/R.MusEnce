package ru.rbarty.ymusence.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudiusLibraryIdTest {
    @Test
    fun acceptsValidAudiusTrackStreamUrls() {
        assertEquals(
            "audius-track_123",
            audiusLibraryTrackId("https://api.audius.co/v1/tracks/track_123/stream")
        )
    }

    @Test
    fun rejectsOtherHostsAndMalformedIds() {
        assertNull(audiusLibraryTrackId("https://example.com/v1/tracks/track_123/stream"))
        assertNull(audiusLibraryTrackId("https://api.audius.co/v1/tracks/../stream"))
        assertNull(audiusLibraryTrackId("https://api.audius.co/v1/tracks//stream"))
    }
}
