package dev.roelstevens.rsvp

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Opens Google Calendar at today and shows nothing itself. The widget can't link there directly:
 * its link would hold the time it was drawn, which is yesterday after midnight.
 */
class OpenCalendarActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val calendar = Intent(Intent.ACTION_VIEW, Uri.parse(calendarTimeUri(System.currentTimeMillis())))
            .setPackage("com.google.android.calendar")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(calendar)
        finish()
    }
}
