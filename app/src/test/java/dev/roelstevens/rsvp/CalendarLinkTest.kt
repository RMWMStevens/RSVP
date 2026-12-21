package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarLinkTest {

    @Test
    fun calendarEventUri_eventId_linksToThatEvent() {
        assertEquals("content://com.android.calendar/events/42", calendarEventUri(42))
    }

    @Test
    fun calendarTimeUri_timeOfTap_linksToThatTime() {
        assertEquals("content://com.android.calendar/time/1797897600000", calendarTimeUri(1_797_897_600_000))
    }
}
