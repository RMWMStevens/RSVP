package dev.roelstevens.rsvp

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Debug builds only: draws the widgets for checks on a phone, so that a screenshot needs no wallpaper and
 * no calendar of the phone's owner. All extras are optional:
 * - `style` (synth, clean, classic) and `background` (0 to 95) are saved, as the app screen does;
 * - `wall` (a colour such as #FFFFFF, or none) is drawn behind the widget;
 * - `events` (mockup, today, none: the message for no events, or many: 40 events under 28 headings) shows
 *   made-up events instead of the calendar. Run `today` between 01:00 and 20:30: later, its 20:30 event
 *   is on or over; earlier, the event that is on began yesterday.
 *
 * `wall` and `events` hold for this one drawing: a resize, an alarm or opening the app draws the calendar
 * again, and another background can drop the wall. So send them with each screenshot.
 *
 * `adb shell am broadcast -n dev.roelstevens.rsvp.debug/dev.roelstevens.rsvp.TestWidgetReceiver
 * --es style clean --ei background 40 --es wall "'#FFFFFF'" --es events mockup`
 */
class TestWidgetReceiver : BroadcastReceiver() {

    // On the drawing thread, so that a signal or alarm never draws at the same time
    override fun onReceive(context: Context, intent: Intent) = drawInBackground { draw(context, intent) }

    private fun draw(context: Context, intent: Intent) {
        var look = savedLook(context)
        intent.getStringExtra("style")?.let { look = look.copy(style = WidgetStyle.valueOf(it.uppercase())) }
        look = look.copy(background = intent.getIntExtra("background", look.background))
        saveLook(context, look)

        val started = SystemClock.elapsedRealtime()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = dayOf(now, zone)
        val content = when (intent.getStringExtra("events")) {
            "mockup" -> MadeUp(today, now, zone).mockup()
            "many" -> MadeUp(today, now, zone).many()
            "today" -> MadeUp(today, now, zone).today()
            "none" -> WidgetContent.Message(R.string.no_events, OpenCalendarActivity::class.java)
            else -> loadContent(context, now, zone).content
        }
        val manager = AppWidgetManager.getInstance(context)
        val loadMillis = SystemClock.elapsedRealtime() - started
        for (id in CalendarWidgetProvider.placed(context, manager)) {
            val drawStarted = SystemClock.elapsedRealtime()
            val size = CalendarWidgetProvider.size(context, manager, id)
            val drawing = CalendarWidgetProvider.drawing(context, manager, id, content, look, today, size)
            intent.getStringExtra("wall")?.let {
                val color = if (it == "none") Color.TRANSPARENT else Color.parseColor(it)
                drawing.views.setInt(android.R.id.background, "setBackgroundColor", color)
            }
            manager.updateAppWidget(id, drawing.views)
            val millis = loadMillis + SystemClock.elapsedRealtime() - drawStarted
            CalendarWidgetProvider.log(id, size, look, drawing, millis)
        }
    }
}

/** The mockup's events, on days from [today], some with a made-up location. */
private class MadeUp(private val today: LocalDate, private val now: Long, private val zone: ZoneId) {
    private val green = 0xFF7CD04A.toInt()
    private val red = 0xFFF4602F.toInt()
    private val blue = 0xFF9EE3E8.toInt()
    private val grey = 0xFFC9C9C9.toInt()
    private val lilac = 0xFFD6A8F7.toInt()
    private var nextId = 0L

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        today.plusDays(day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun timed(title: String, color: Int, begin: Long, end: Long, location: String? = null) =
        CalendarEvent(++nextId, 1, "Made up", title, color, begin, end, allDay = false, location = location)

    /** An all-day event from day [first] to day [last], stored in UTC with an exclusive end. */
    private fun allDay(
        title: String,
        color: Int,
        first: Long,
        last: Long = first,
        location: String? = null,
    ): CalendarEvent {
        fun utc(day: Long) = today.plusDays(day).toEpochDay() * 86_400_000
        return CalendarEvent(
            ++nextId, 1, "Made up", title, color, utc(first), utc(last + 1), allDay = true, location = location,
        )
    }

    private fun content(events: List<CalendarEvent>) =
        WidgetContent.Events(agenda(events, setOf(1), now, zone), zone)

    fun mockup() = content(
        listOf(
            allDay("Wegwerkzaamheden A2", green, -29, 3, location = "Knooppunt Voorbeeld"),
            timed("Sterren kijken", lilac, at(-1, 23), at(1, 1)),
            timed(
                "Pizza-avond", blue, now - 3_600_000, now + 5_400_000,
                location = "Proeflokaal De Verzonnen Haven, Voorbeeldstraat 123, 1234 AB Nergenshuizen, Nederland",
            ),
            allDay("Klusdag plafond", red, 1, location = "Schuur"),
            allDay("Vrije dag", red, 1),
            timed("Wandelen", blue, at(1, 8, 30), at(1, 10)),
            timed("Conferentie", grey, at(2, 7), at(2, 17)),
            timed("Wandelen", blue, at(3, 8, 30), at(3, 10)),
            timed("Muziekles", lilac, at(3, 19), at(3, 20)),
            timed("Kapper", green, at(4, 11), at(4, 12)),
        ),
    )

    /** The design's events of today, one on now for 15 more minutes. */
    fun today() = content(
        listOf(
            allDay("Wegwerkzaamheden A2", green, 0),
            timed("Pizza-avond", blue, now - 3_600_000, now + 900_000),
            timed("Cadeau kopen voor het feestje van zaterdag", red, at(0, 20, 30), at(0, 21)),
            timed("Sterren kijken", lilac, at(0, 23), at(0, 23, 15)),
            timed("Vuilnis buiten zetten", grey, at(0, 23, 30), at(0, 23, 45)),
        ),
    )

    /** 40 events under 28 headings: 14 ranges that are on, then 14 days. */
    fun many() = content(
        (1L..14L).map { allDay("Project $it", green, -it, it) } +
            (0 until 26).map { allDay("Een afspraak met een lange titel $it", blue, 1L + it % 14) },
    )
}
