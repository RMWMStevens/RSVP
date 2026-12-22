package dev.roelstevens.rsvp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import java.time.ZoneId

private const val ACTION_REDRAW = "dev.roelstevens.rsvp.REDRAW"

/** The width of a widget of which the home screen tells no size. */
private const val DEFAULT_WIDTH_DP = 250

/**
 * The widget. Nothing runs between two changes: one alarm redraws it at the next start or end of an
 * event, or at midnight. In Classic the home screen keeps the date current by itself (TextClock).
 */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Another language or region orders the date differently; a new zone or time can change the day
        val redraws = listOf(
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            ACTION_REDRAW,
        )
        if (intent.action in redraws) redraw(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        draw(context, appWidgetManager, appWidgetIds)
    }

    /** A widget got another size: the drawn date and headings wrap at its width. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        draw(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDisabled(context: Context) {
        setAlarm(context, null)
    }

    companion object {
        /** Draws every placed widget again. */
        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, placed(context, manager))
        }

        fun placed(context: Context, manager: AppWidgetManager): IntArray =
            manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))

        fun widthDp(manager: AppWidgetManager, id: Int): Int =
            manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                .takeIf { it > 0 } ?: DEFAULT_WIDTH_DP

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val started = SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val today = dayOf(now, zone)
            val look = savedLook(context)
            val loaded = loadContent(context, now, zone)
            val loadMillis = SystemClock.elapsedRealtime() - started
            for (id in ids) {
                val drawStarted = SystemClock.elapsedRealtime()
                val drawing = drawWidget(context, loaded.content, look, today, widthDp(manager, id))
                manager.updateAppWidget(id, drawing.views)
                if (BuildConfig.DEBUG) {
                    val millis = loadMillis + SystemClock.elapsedRealtime() - drawStarted
                    log(id, loaded.content, look, drawing, millis)
                }
            }
            // A drawn date does not move by itself, so it needs midnight also when there are no events
            val nextMidnight = midnight(today.plusDays(1), zone)
            setAlarm(context, loaded.nextChange ?: nextMidnight.takeIf { look.style.drawnText })
        }

        /** Logs the size of an update and how long loading and drawing it took. */
        fun log(id: Int, content: WidgetContent, look: Look, drawing: WidgetDrawing, millis: Long) {
            val events = (content as? WidgetContent.Events)?.agenda?.sections?.sumOf { it.events.size } ?: 0
            val parcel = Parcel.obtain()
            drawing.views.writeToParcel(parcel, 0)
            Log.d(
                "RSVP",
                "Update of widget $id: ${look.style} ${look.background}%, $events events, " +
                    "${parcel.dataSize()} bytes, ${drawing.imageBytes} image bytes, $millis ms",
            )
            parcel.recycle()
        }

        /** Sets the one alarm to [at], or removes it. */
        private fun setAlarm(context: Context, at: Long?) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val redraw = PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_REDRAW),
                PendingIntent.FLAG_IMMUTABLE,
            )
            // RTC does not wake the phone: with the screen off the alarm fires when it next wakes.
            // AllowWhileIdle: without it the alarm does not fire in battery saver
            when {
                at == null -> alarms.cancel(redraw)
                alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC, at, redraw)
                // Android 12 lets the user take exact alarms away: then the redraw can come late
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC, at, redraw)
            }
        }
    }
}
