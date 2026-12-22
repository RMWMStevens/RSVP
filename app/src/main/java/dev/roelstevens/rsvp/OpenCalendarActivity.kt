package dev.roelstevens.rsvp

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Opens Google Calendar at the tapped event or day, or else at today, and shows nothing itself. The
 * widget can't link to today directly: its link would hold the time it was drawn, which is yesterday
 * after midnight.
 */
class OpenCalendarActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = if (intent.hasExtra(EXTRA_EVENT_ID)) {
            val eventId = intent.getLongExtra(EXTRA_EVENT_ID, 0)
            // The row's extras hold begin and end, which pick the tapped occurrence of a repeating event
            Intent(Intent.ACTION_VIEW, Uri.parse(calendarEventUri(eventId))).putExtras(intent)
        } else {
            val time = intent.getLongExtra(EXTRA_TIME, System.currentTimeMillis())
            Intent(Intent.ACTION_VIEW, Uri.parse(calendarTimeUri(time)))
        }
        startActivity(link.setPackage("com.google.android.calendar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
