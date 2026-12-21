package dev.roelstevens.rsvp

/** Returns the link that opens a calendar app on the day of [millis] (milliseconds since 1970). */
fun calendarTimeUri(millis: Long): String = "content://com.android.calendar/time/$millis"

/** Returns the link that opens a calendar app at the event with [id]. */
fun calendarEventUri(id: Long): String = "content://com.android.calendar/events/$id"
