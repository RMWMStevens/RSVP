package dev.roelstevens.rsvp

/** Returns the link that opens a calendar app on the day of [millis] (milliseconds since 1970). */
fun calendarTimeUri(millis: Long): String = "content://com.android.calendar/time/$millis"
