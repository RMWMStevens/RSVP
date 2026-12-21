package dev.roelstevens.rsvp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.widget.RemoteViews

/** The widget: today's date. The home screen keeps the date current by itself (TextClock). */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Another language or region can order the date differently
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            val manager = AppWidgetManager.getInstance(context)
            onUpdate(context, manager, manager.getAppWidgetIds(ComponentName(context, javaClass)))
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pattern = DateFormat.getBestDateTimePattern(context.resources.configuration.locales[0], "EEEdMMM")
        val openCalendar = PendingIntent.getActivity(
            context,
            0,
            Intent(context, OpenCalendarActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.calendar_widget).apply {
            setCharSequence(R.id.date, "setFormat12Hour", pattern)
            setCharSequence(R.id.date, "setFormat24Hour", pattern)
            setOnClickPendingIntent(R.id.date_tap, openCalendar)
        }
        appWidgetManager.updateAppWidget(appWidgetIds, views)
    }
}
