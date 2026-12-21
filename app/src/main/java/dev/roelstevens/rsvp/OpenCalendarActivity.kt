package dev.roelstevens.rsvp

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract

/**
 * Opens Google Calendar at the tapped event, or else at today, and shows nothing itself. The widget
 * can't link to today directly: its link would hold the time it was drawn, which is yesterday after
 * midnight.
 */
class OpenCalendarActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = if (intent.action == ACTION_OPEN_EVENT) {
            val eventId = intent.getLongExtra(EXTRA_EVENT_ID, 0)
            // Begin and end pick the tapped occurrence of a repeating event
            Intent(Intent.ACTION_VIEW, Uri.parse(calendarEventUri(eventId)))
                .putExtra(
                    CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                    intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0),
                )
                .putExtra(
                    CalendarContract.EXTRA_EVENT_END_TIME,
                    intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0),
                )
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(calendarTimeUri(System.currentTimeMillis())))
        }
        startActivity(link.setPackage("com.google.android.calendar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
