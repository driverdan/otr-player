package app.otrplayer

import app.otrplayer.data.Recording
import app.otrplayer.playback.archiveUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveUrlTest {
    private fun url(file: String) = archiveUrl("https://archive.org/download/", Recording("OTRR_X_Singles", file, null, 0))
        .removePrefix("https://archive.org/download/OTRR_X_Singles/")

    @Test fun `reserved characters are escaped`() {
        assertEquals("A%20B.mp3", url("A B.mp3"))
        assertEquals("No%20%231%20100%25%3F.mp3", url("No #1 100%?.mp3"))
        assertEquals("a%20%2B%20b%20%26%20c.mp3", url("a + b & c.mp3"))
    }

    @Test fun `slashes separate folders`() = assertEquals("1950/Show%201.mp3", url("1950/Show 1.mp3"))

    @Test fun `apostrophes and accents are escaped as UTF-8`() {
        assertEquals("Duffy%27s%20Caf%C3%A9.mp3", url("Duffy's Café.mp3"))
        assertEquals("Have%20Gun%E2%80%94Will.mp3", url("Have Gun—Will.mp3"))
    }

    @Test fun `every encoded name decodes to the original`() {
        val name = "x #%?/ 'é—&+=;:@\$,!()[]{}|\\^`\"<>~.mp3"
        assertEquals("/download/OTRR_X_Singles/$name", java.net.URI("https://archive.org/download/OTRR_X_Singles/" + url(name)).path)
    }
}
