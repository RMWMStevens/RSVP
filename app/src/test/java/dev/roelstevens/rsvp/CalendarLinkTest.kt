package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarLinkTest {

    @Test
    fun calendarTimeUri_timeOfTap_linksToThatTime() {
        assertEquals("content://com.android.calendar/time/1797897600000", calendarTimeUri(1_797_897_600_000))
    }
}
