package dev.roelstevens.rsvp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import java.time.ZoneId

private const val ACTION_REDRAW = "dev.roelstevens.rsvp.REDRAW"

/**
 * The widget. Nothing runs between two changes: one alarm redraws it at the next start or end of an
 * event, or at midnight. The home screen keeps the date in its header current by itself (TextClock).
 */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Another language or region can order the date differently
        if (intent.action == Intent.ACTION_LOCALE_CHANGED || intent.action == ACTION_REDRAW) redraw(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        draw(context, appWidgetManager, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        setAlarm(context, null)
    }

    companion object {
        /** Draws every placed widget again. */
        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
            draw(context, manager, ids)
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val started = SystemClock.elapsedRealtime()
            val drawing = drawWidget(context, System.currentTimeMillis(), ZoneId.systemDefault())
            manager.updateAppWidget(ids, drawing.views)
            setAlarm(context, drawing.nextChange)
            if (BuildConfig.DEBUG) {
                val millis = SystemClock.elapsedRealtime() - started
                val parcel = Parcel.obtain()
                drawing.views.writeToParcel(parcel, 0)
                Log.d("RSVP", "Update: ${drawing.events} events, ${parcel.dataSize()} bytes, $millis ms")
                parcel.recycle()
            }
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
