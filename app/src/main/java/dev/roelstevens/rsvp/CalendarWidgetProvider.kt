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
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.CalendarContract
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

private const val ACTION_REDRAW = "dev.roelstevens.rsvp.REDRAW"
private const val ACTION_REFRESH = "dev.roelstevens.rsvp.REFRESH"
private const val ACTION_LABEL = "dev.roelstevens.rsvp.LABEL"
private const val EXTRA_LABEL = "label"

/** How long the refresh button shows its turning ring. */
private const val RING_MILLIS = 1_000L

/** When the list is read again after a refresh: the sync it asked for is reported much later. */
private const val SECOND_READ_MILLIS = 20_000L

/** How soon a redraw is tried again when reading the calendars failed. Also in [loadedContent]. */
const val RETRY_MILLIS = 15 * 60_000L

/** How long a redraw asked by a signal waits, so that signals in a row join one redraw. */
private const val SIGNAL_REDRAW_MILLIS = 1_000L

/** The smallest screen width in dp from which Android calls a device a tablet. */
private const val TABLET_WIDTH_DP = 600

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
 * alarm redraws both at the next start or end of an event, at the next minute of a time left, at midnight,
 * 20 seconds after a refresh, or 15 minutes after a failed read. [SignalReceiver] redraws them after a
 * change from outside, and [TextSizeJob] after a new text or display size. In Classic the home screen keeps
 * the date current by itself (TextClock).
 */
open class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REDRAW -> drawInBackground { redraw(context) }
            ACTION_REFRESH -> refresh(context)
            ACTION_LABEL -> drawInBackground { showLabel(context, intent) }
            else -> super.onReceive(context, intent)
        }
    }

    /** The label button's tap: filters that widget by the label the intent names, or by none. */
    private fun showLabel(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(context)
        if (id !in placed(context, manager)) return
        SettingsStore(preferences(context)).setShow(id, intent.getStringExtra(EXTRA_LABEL))
        draw(context, manager, intArrayOf(id))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        drawInBackground { SettingsStore(preferences(context)).remove(appWidgetIds) }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        drawInBackground { draw(context, appWidgetManager, appWidgetIds) }
    }

    /**
     * A widget got another size. In the first widget, the height and the width pick the layout, the drawn
     * texts wrap at the width, and the width says whether the time has room at the right of the title. In the
     * today widget, the width picks one or two lines per event and narrow rows, how wide a one-line row's
     * time can get, and whether it shows the length.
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
            // A tablet's or fold's drawing can hold a layout per size, and Android changes none of them in
            // part: there the ring comes with the whole widget
            val whole = changesSize(context)
            redraw(context, ring = whole)
            if (!whole) showRing(context, true)
            drawer.postDelayed({
                if (whole) redraw(context) else showRing(context, false)
                pending.finish()
            }, RING_MILLIS)
        }
    }

    companion object {
        // Only in memory: if Android stops the process, the next alarm or signal reads the list anyway
        private var secondReadAt = 0L

        // When the standing alarm redraws, so that a failed read keeps an earlier one. In memory only,
        // like secondReadAt: after a process stop the alarm still fires, but its time is not known here
        private var lastAlarmAt = 0L

        /** The button's tap. */
        fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CalendarWidgetProvider::class.java)
                .setAction(ACTION_REFRESH)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE,
        )

        /** The tap on the label button of widget [id], which shows [next], null for all. */
        fun labelIntent(context: Context, id: Int, next: String?): PendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, CalendarWidgetProvider::class.java)
                .setAction(ACTION_LABEL)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(EXTRA_LABEL, next)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // The widgets that a queued drawing still has to draw
        private val waiting = mutableSetOf<Int>()

        /** Told each drawing of a widget, on the drawing thread: [AppEditActivity] shows it too. */
        @Volatile
        var onDrawn: ((id: Int, views: RemoteViews) -> Unit)? = null

        /**
         * Draws [ids] on the drawing thread. Calls that come while that drawing waits join it, so that a
         * moving slider never queues up old values.
         */
        fun drawSoon(context: Context, ids: List<Int>) {
            val application = context.applicationContext
            val queue = synchronized(waiting) { waiting.isEmpty().also { waiting.addAll(ids) } }
            if (!queue) return
            drawer.post {
                val manager = AppWidgetManager.getInstance(application)
                val due = synchronized(waiting) { waiting.toList().also { waiting.clear() } }
                val placed = placed(application, manager)
                draw(application, manager, due.filter { it in placed }.toIntArray())
            }
        }

        /** Reads the calendars once, for every widget that is drawn or set up. */
        fun read(context: Context, now: Long, zone: ZoneId, days: Int): CalendarData =
            if (hasCalendarAccess(context)) {
                CalendarData(true, readCalendars(context), readEvents(context, now, zone, days))
            } else {
                CalendarData(false, null, null)
            }

        /** Draws every placed widget again, on the drawing thread. [then] is told whether there is one. */
        fun redrawLater(context: Context, then: (widgets: Boolean) -> Unit = {}) {
            val application = context.applicationContext
            drawer.post {
                redraw(application)
                then(placed(application, AppWidgetManager.getInstance(application)).isNotEmpty())
            }
        }

        /** Draws every placed widget again. Call it on the drawing thread. */
        fun redraw(context: Context, ring: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, placed(context, manager), ring)
        }

        private val signalRedrawWaits = AtomicBoolean()

        /**
         * Redraws every placed widget in [SIGNAL_REDRAW_MILLIS]. Signals that come meanwhile join that redraw: it
         * reads the calendars when it runs. If Android stops the process first, the next alarm redraws.
         */
        fun redrawAfterSignal(context: Context) {
            val application = context.applicationContext
            if (signalRedrawWaits.getAndSet(true)) return
            drawer.postDelayed({
                signalRedrawWaits.set(false)
                redraw(application)
            }, SIGNAL_REDRAW_MILLIS)
        }

        /** Returns every placed widget, of both kinds. */
        fun placed(context: Context, manager: AppWidgetManager): IntArray =
            ids(context, manager, CalendarWidgetProvider::class.java) +
                ids(context, manager, TodayWidgetProvider::class.java)

        private fun ids(context: Context, manager: AppWidgetManager, provider: Class<*>): IntArray =
            manager.getAppWidgetIds(ComponentName(context, provider))

        /**
         * Draws the placed widget [id], in the way of its kind: for one size, or on a tablet or fold for the
         * sizes the home screen can give it, as many as one update holds within [MAX_UPDATE_BYTES]. [finish]
         * gets the views of each size as it is drawn, also of one the update then drops for the byte limit.
         */
        fun drawing(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            content: WidgetContent,
            widget: DrawnWidget,
            today: LocalDate,
            ring: Boolean = false,
            finish: (RemoteViews) -> Unit = {},
        ): WidgetDrawing {
            val todayWidget = id in ids(context, manager, TodayWidgetProvider::class.java)
            fun draw(size: WidgetSize, images: LinkedHashMap<Any, Bitmap>): WidgetDrawing {
                val drawing = if (todayWidget) {
                    drawTodayWidget(context, content, widget, size, images)
                } else {
                    drawWidget(context, content, widget, today, size, images, ring)
                }
                finish(drawing.views)
                return drawing
            }
            val options = manager.getAppWidgetOptions(id)
            val textScale = widget.settings.look.textScale(context.resources.configuration.fontScale)
            val sizes = if (changesSize(context)) {
                launcherSizes(context, options, textScale, todayWidget, widget.settings.time)
            } else {
                emptyMap()
            }
            return if (needDrawingEach(sizes.values, todayWidget, textScale, widget.settings.time)) {
                drawEach(sizes, ::draw)
            } else {
                draw(uprightSize(options, textScale), LinkedHashMap())
            }
        }

        /** The size of a placed widget with the screen upright: the narrowest width and the tallest height. */
        private fun uprightSize(options: Bundle, textScale: Float): WidgetSize = widgetSize(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            textScale,
        )

        /**
         * Returns whether this is a tablet or a fold: there the home screen can change a widget's size, when the
         * screen turns or unfolds, without telling RSVP.
         */
        private fun changesSize(context: Context): Boolean =
            context.resources.configuration.smallestScreenWidthDp >= TABLET_WIDTH_DP ||
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)

        /**
         * Returns the sizes to draw, in the order to draw them (see [pickSizes]), keyed by the size in dp to
         * send each drawing for: the smallest of the home screen's sizes that it serves.
         */
        private fun launcherSizes(
            context: Context,
            options: Bundle,
            textScale: Float,
            todayWidget: Boolean,
            time: TimeSetting,
        ): Map<SizeF, WidgetSize> {
            // The typed variant came with Android 13, and RSVP runs on 12
            @Suppress("DEPRECATION")
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            val screenWidth = context.resources.configuration.screenWidthDp
            val widgetSizes = sizes.map { widgetSize(it.width.toInt(), it.height.toInt(), textScale) }
            return pickSizes(widgetSizes, screenWidth, todayWidget, textScale, time).associate { served ->
                val (width, height) = smallestOf(served.map { sizes[it].width to sizes[it].height })
                SizeF(width, height) to widgetSize(width.toInt(), height.toInt(), textScale)
            }
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, ring: Boolean = false) {
            if (ids.isEmpty()) return
            val started = SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val today = dayOf(now, zone)
            val store = SettingsStore(preferences(context))
            // Every placed widget, also one that is not drawn now: the one alarm is for all of them
            val all = (placed(context, manager) + ids).distinct()
            val widgets = try {
                val data = read(context, now, zone, all.maxOf { store.settings(it).days })
                all.associateWith { loadWidget(store, data, it, now, zone) }
            } catch (e: Exception) {
                // Without the list no next change can be computed: try again soon, so a failed read does not
                // leave the widgets without a redraw. An earlier redraw of the standing alarm stays, and so
                // does the second read after a refresh
                logFailure("Reading the calendars failed", e)
                // The read can take long: an alarm that came due meanwhile has fired, so count from the failure
                val failedAt = System.currentTimeMillis()
                val retryAt = nextRedraw(failedAt + RETRY_MILLIS, lastAlarmAt, failedAt)
                setAlarm(context, nextRedraw(retryAt, secondReadAt, failedAt))
                TextSizeJob.waitForChange(context)
                return
            }
            val loadMillis = SystemClock.elapsedRealtime() - started
            for (id in ids) {
                try {
                    val drawStarted = SystemClock.elapsedRealtime()
                    val (widget, loaded) = widgets.getValue(id)
                    val drawing = drawing(context, manager, id, loaded.content, widget, today, ring)
                    manager.updateAppWidget(id, drawing.views)
                    onDrawn?.invoke(id, drawing.views)
                    if (BuildConfig.DEBUG) {
                        val millis = loadMillis + SystemClock.elapsedRealtime() - drawStarted
                        log(id, widget.settings.look, drawing, millis)
                    }
                } catch (e: Exception) {
                    // One update can fail, for example when it is too large for Android: the other widgets
                    // still draw, and the alarm below still stands
                    logFailure("Drawing widget $id failed", e)
                }
            }
            // A drawn date and what TalkBack reads of it do not move by themselves, so they need midnight also
            // without calendar access or a picked calendar
            val nextMidnight = midnight(today.plusDays(1), zone)
            val change = widgets.values.map { (_, loaded) -> loaded.nextChange ?: nextMidnight }.minOrNull()
            val next = nextRedraw(change, secondReadAt, now)
            setAlarm(context, next)
            TextSizeJob.waitForChange(context)
            if (BuildConfig.DEBUG) Log.d("RSVP", "Next redraw in ${next?.let { (it - now) / 1000 }} s")
        }

        // A release logs only the type: the message can hold event text
        private fun logFailure(what: String, e: Exception) {
            if (BuildConfig.DEBUG) Log.e("RSVP", what, e) else Log.e("RSVP", "$what: ${e.javaClass.name}")
        }

        /** Logs the widget's size, the size of the update and how long loading and drawing it took. */
        fun log(id: Int, look: Look, drawing: WidgetDrawing, millis: Long) {
            val sizes = drawing.sizes.joinToString(" + ") { "${it.widthDp} dp wide${if (it.low) ", low" else ""}" }
            Log.d(
                "RSVP",
                "Update of widget $id, $sizes: " +
                    "${look.style} ${look.background}%, ${drawing.events} events, " +
                    "${drawing.views.parcelBytes()} bytes, ${drawing.imageBytes} image bytes, $millis ms",
            )
        }

        private fun showRing(context: Context, ring: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            // Android adds these two changes to each widget's last drawing, whatever its layout. A widget
            // without a header has no button, and skips them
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

        /** Sets the one alarm to [at], or removes it, and remembers the requested [at] for a failed read. */
        private fun setAlarm(context: Context, at: Long?) {
            lastAlarmAt = at ?: 0L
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
