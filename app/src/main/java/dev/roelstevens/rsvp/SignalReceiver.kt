package dev.roelstevens.rsvp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// What can change the widgets from outside: the calendars, the clock, the language. After a restart and an
// update Android asks the widgets themselves to redraw
private val SIGNALS = setOf(
    Intent.ACTION_PROVIDER_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_LOCALE_CHANGED,
)

/**
 * Redraws the widgets after a change from outside. It is exported, because the calendar storage is an
 * app of its own. It ignores what a message holds, so another app can at most cause a redraw. Signals in
 * a row join one redraw, which waits a second: any app can send them in a loop.
 */
class SignalReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in SIGNALS) CalendarWidgetProvider.redrawAfterSignal(context)
    }
}
