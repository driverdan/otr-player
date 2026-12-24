package app.otrplayer

import app.otrplayer.data.searchText
import app.otrplayer.ui.displayDate
import app.otrplayer.ui.displayDuration
import app.otrplayer.ui.displaySize
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun `dates show only what is known`() {
        assertEquals("Mar 29, 1950", displayDate("1950-03-29"))
        assertEquals("Oct 1948", displayDate("1948-10-xx"))
        assertEquals("Oct 1960", displayDate("1960-10-1x"))
        assertEquals("1948", displayDate("1948-xx-xx"))
        assertEquals("1940", displayDate("1940-xx-01"))
        assertEquals("1944", displayDate("1944-1x-04"))
        assertEquals("1930s", displayDate("193x-xx-xx"))
        assertEquals("Mar 12, year unknown", displayDate("xxxx-03-12"))
        assertEquals("Date unknown", displayDate("xxxx-xx-xx"))
        assertEquals("Date unknown", displayDate("xxxx-xx-07"))
    }

    @Test fun `durations and sizes`() {
        assertEquals("0:09", displayDuration(9_999))
        assertEquals("29:09", displayDuration(1_749_000))
        assertEquals("1:00:05", displayDuration(3_605_000))
        assertEquals("6.6 MB", displaySize(6_600_000))
        assertEquals("14 MB", displaySize(14_000_000))
        assertEquals("25.3 GB", displaySize(25_300_000_000))
    }

    @Test fun `search text matches the catalog builder`() {
        assertEquals("duffys tavern", searchText("Duffy's Tavern"))
        assertEquals("duffys", searchText("DUFFY’S"))
        assertEquals("the hitch hiker", searchText("  The Hitch-Hiker! "))
        assertEquals("cafe", searchText("Café"))
        assertEquals("", searchText("\"*-"))
    }
}
