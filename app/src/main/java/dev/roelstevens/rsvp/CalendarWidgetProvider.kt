package dev.roelstevens.rsvp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.provider.CalendarContract
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import java.time.ZoneId
import java.util.concurrent.Executors

private const val ACTION_REDRAW = "dev.roelstevens.rsvp.REDRAW"
private const val ACTION_REFRESH = "dev.roelstevens.rsvp.REFRESH"

/** How long the refresh button shows its turning ring. */
private const val RING_MILLIS = 1_000L

/** When the list is read again after a refresh: the sync it asked for is reported much later. */
private const val SECOND_READ_MILLIS = 20_000L

// One thread for all drawing, so that two signals never draw at the same time
private val drawer = Executors.newSingleThreadExecutor()

/** Runs [work] on the drawing thread, and keeps the process alive until it is done. */
fun BroadcastReceiver.drawInBackground(work: () -> Unit) {
    val pending = goAsync()
    drawer.execute {
        try {
            work()
        } finally {
            pending.finish()
        }
    }
}

/**
 * The widget. Nothing runs between two changes: one alarm redraws it at the next start or end of an
 * event, at the next minute of a time left, or at midnight. [SignalReceiver] redraws it after a
 * change from outside. The home screen keeps the date in its header current by itself (TextClock).
 */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REDRAW -> drawInBackground { redraw(context) }
            ACTION_REFRESH -> refresh(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        drawInBackground { draw(context, appWidgetManager, appWidgetIds) }
    }

    override fun onDisabled(context: Context) {
        drawInBackground { setAlarm(context, null) }
    }

    /** Redraws, asks the phone to sync, and turns the button into a ring for a moment. */
    private fun refresh(context: Context) {
        val pending = goAsync()
        drawer.execute {
            syncCalendars()
            secondReadAt = System.currentTimeMillis() + SECOND_READ_MILLIS
            redraw(context)
            showRing(context, true)
            Handler(Looper.getMainLooper()).postDelayed({
                drawer.execute {
                    showRing(context, false)
                    pending.finish()
                }
            }, RING_MILLIS)
        }
    }

    companion object {
        // Only in memory: if Android stops the process, the next alarm or signal reads the list anyway
        private var secondReadAt = 0L

        /** The button's tap. */
        fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CalendarWidgetProvider::class.java)
                .setAction(ACTION_REFRESH)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE,
        )

        /** Draws every placed widget again, on the drawing thread. */
        fun redrawLater(context: Context) {
            val application = context.applicationContext
            drawer.execute { redraw(application) }
        }

        /** Draws every placed widget again. Call it on the drawing thread. */
        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, placed(context, manager))
        }

        private fun placed(context: Context, manager: AppWidgetManager): IntArray =
            manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val started = SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            val drawing = drawWidget(context, now, ZoneId.systemDefault())
            manager.updateAppWidget(ids, drawing.views)
            val next = listOfNotNull(drawing.nextChange, secondReadAt.takeIf { it > now }).minOrNull()
            setAlarm(context, next)
            if (BuildConfig.DEBUG) {
                val millis = SystemClock.elapsedRealtime() - started
                val parcel = Parcel.obtain()
                drawing.views.writeToParcel(parcel, 0)
                Log.d(
                    "RSVP",
                    "Update: ${drawing.events} events, ${parcel.dataSize()} bytes, $millis ms, " +
                        "next in ${next?.let { (it - now) / 1000 }} s",
                )
                parcel.recycle()
            }
        }

        private fun showRing(context: Context, ring: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val views = RemoteViews(context.packageName, R.layout.calendar_widget)
            views.setViewVisibility(R.id.refresh_icon, if (ring) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.refresh_ring, if (ring) View.VISIBLE else View.GONE)
            manager.partiallyUpdateAppWidget(placed(context, manager), views)
        }

        /**
         * Asks Android to sync every calendar account: naming one needs a permission that RSVP has no
         * other use for. Offline, the sync runs later.
         */
        private fun syncCalendars() {
            val extras = Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
            ContentResolver.requestSync(null, CalendarContract.AUTHORITY, extras)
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
