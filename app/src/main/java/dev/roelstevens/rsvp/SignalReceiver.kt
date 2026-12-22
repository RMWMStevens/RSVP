package dev.roelstevens.rsvp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// What can change the widget from outside: the calendars, the clock, the language, a restart, an update
private val SIGNALS = setOf(
    Intent.ACTION_PROVIDER_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
)

/**
 * Redraws the widget after a change from outside. It is exported, because the calendar storage is an
 * app of its own. It ignores what a message holds, so another app can at most cause a redraw.
 */
class SignalReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in SIGNALS) drawInBackground { CalendarWidgetProvider.redraw(context) }
    }
}
