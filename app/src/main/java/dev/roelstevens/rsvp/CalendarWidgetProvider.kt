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
import android.os.HandlerThread
import android.os.Parcel
import android.os.SystemClock
import android.provider.CalendarContract
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId

private const val ACTION_REDRAW = "dev.roelstevens.rsvp.REDRAW"
private const val ACTION_REFRESH = "dev.roelstevens.rsvp.REFRESH"

/** How long the refresh button shows its turning ring. */
private const val RING_MILLIS = 1_000L

/** When the list is read again after a refresh: the sync it asked for is reported much later. */
private const val SECOND_READ_MILLIS = 20_000L

// One thread for all drawing, so that two signals never draw at the same time
private val drawer = Handler(HandlerThread("drawing").apply { start() }.looper)

/** Runs [work] on the drawing thread, and keeps the process alive until it is done. */
fun BroadcastReceiver.drawInBackground(work: () -> Unit) {
    val pending = goAsync()
    drawer.post {
        try {
            work()
        } finally {
            pending.finish()
        }
    }
}

/**
 * The widget, and through [TodayWidgetProvider] the today widget. Nothing runs between two changes: one
 * alarm redraws both at the next start or end of an event, at the next minute of a time left, at
 * midnight, or 20 seconds after a refresh. [SignalReceiver] redraws them after a change from outside, and
 * [TextSizeJob] after a new text or display size. In Classic the home screen keeps the date current by
 * itself (TextClock).
 */
open class CalendarWidgetProvider : AppWidgetProvider() {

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

    /**
     * A widget got another size. In the first widget, the height picks the layout and the drawn texts wrap at
     * the width. In the today widget, the width picks one or two lines per event.
     */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        drawInBackground { draw(context, appWidgetManager, intArrayOf(appWidgetId)) }
    }

    /** The last widget of one kind is gone. One of the other kind still needs the alarm. */
    override fun onDisabled(context: Context) {
        drawInBackground {
            if (placed(context, AppWidgetManager.getInstance(context)).isEmpty()) setAlarm(context, null)
        }
    }

    /** Redraws, asks the phone to sync, and turns the button into a ring for a moment. */
    private fun refresh(context: Context) {
        val pending = goAsync()
        drawer.post {
            syncCalendars()
            secondReadAt = System.currentTimeMillis() + SECOND_READ_MILLIS
            redraw(context)
            showRing(context, true)
            drawer.postDelayed({
                showRing(context, false)
                pending.finish()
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

        /** Draws every placed widget again, on the drawing thread. [then] is told whether there is one. */
        fun redrawLater(context: Context, then: (widgets: Boolean) -> Unit = {}) {
            val application = context.applicationContext
            drawer.post {
                redraw(application)
                then(placed(application, AppWidgetManager.getInstance(application)).isNotEmpty())
            }
        }

        /** Draws every placed widget again. Call it on the drawing thread. */
        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, placed(context, manager))
        }

        /** Returns every placed widget, of both kinds. */
        fun placed(context: Context, manager: AppWidgetManager): IntArray =
            ids(context, manager, CalendarWidgetProvider::class.java) +
                ids(context, manager, TodayWidgetProvider::class.java)

        private fun ids(context: Context, manager: AppWidgetManager, provider: Class<*>): IntArray =
            manager.getAppWidgetIds(ComponentName(context, provider))

        /** Draws the placed widget [id], in the way of its kind. */
        fun drawing(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            content: WidgetContent,
            look: Look,
            today: LocalDate,
            size: WidgetSize,
        ): WidgetDrawing =
            if (id in ids(context, manager, TodayWidgetProvider::class.java)) {
                drawTodayWidget(context, content, look, size)
            } else {
                drawWidget(context, content, look, today, size)
            }

        /** The size of a placed widget with the screen upright: the narrowest width and the tallest height. */
        fun size(context: Context, manager: AppWidgetManager, id: Int): WidgetSize {
            val options = manager.getAppWidgetOptions(id)
            return widgetSize(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
                context.resources.configuration.fontScale,
            )
        }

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
                val size = size(context, manager, id)
                val drawing = drawing(context, manager, id, loaded.content, look, today, size)
                manager.updateAppWidget(id, drawing.views)
                if (BuildConfig.DEBUG) {
                    val millis = loadMillis + SystemClock.elapsedRealtime() - drawStarted
                    log(id, size, look, drawing, millis)
                }
            }
            // A drawn date does not move by itself, so it needs midnight also without calendar access or a picked
            // calendar
            val nextMidnight = midnight(today.plusDays(1), zone)
            val change = loaded.nextChange ?: nextMidnight.takeIf { look.style.drawnText }
            val next = nextRedraw(change, secondReadAt, now)
            setAlarm(context, next)
            TextSizeJob.waitForChange(context)
            if (BuildConfig.DEBUG) Log.d("RSVP", "Next redraw in ${next?.let { (it - now) / 1000 }} s")
        }

        /** Logs the widget's size, the size of the update and how long loading and drawing it took. */
        fun log(id: Int, size: WidgetSize, look: Look, drawing: WidgetDrawing, millis: Long) {
            val parcel = Parcel.obtain()
            drawing.views.writeToParcel(parcel, 0)
            Log.d(
                "RSVP",
                "Update of widget $id, ${size.widthDp} dp wide${if (size.low) ", low" else ""}: " +
                    "${look.style} ${look.background}%, ${drawing.events} events, " +
                    "${parcel.dataSize()} bytes, ${drawing.imageBytes} image bytes, $millis ms",
            )
            parcel.recycle()
        }

        private fun showRing(context: Context, ring: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            // Android adds these two changes to each widget's last drawing, whatever its layout. A low
            // widget has no button, and skips them
            val views = RemoteViews(context.packageName, R.layout.calendar_widget)
            views.setViewVisibility(R.id.refresh_icon, if (ring) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.refresh_ring, if (ring) View.VISIBLE else View.GONE)
            manager.partiallyUpdateAppWidget(ids(context, manager, CalendarWidgetProvider::class.java), views)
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
