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
 * - `style` (a name of [WidgetStyle], such as metro), `background` (0 to 95), `space` (20 to 140), `day` (20 to
 *   140, the space above a day heading), `text` (80 to 130) and `date` (60 to 130), the sliders of the look,
 *   are saved for every widget;
 * - `place` (left or right) and `length` (0 or 1) are the place of the time and whether its length shows, saved
 *   for every widget like the sliders; any other value fails, as for `events`;
 * - `wall` (a colour such as #FFFFFF, or none) is drawn behind the widget, also in the widget that an open
 *   [AppEditActivity] draws;
 * - `events` (mockup, today, none: the message for no events, many: 40 events under 28 headings, colors:
 *   event colours that are hard to see on a card, ranges: events of several days that start later, long:
 *   100 events whose title, location and calendar name go through [cutText] at full length, with letters that
 *   take 3 bytes each in UTF-8, the most per character, to measure the largest update, or crowd: 100 events
 *   that all differ, each with a long title and place, to measure the most text images) shows made-up events
 *   instead of the calendar, in five made-up calendars with the labels Me, Work and Others.
 *   Run `today` between 01:00 and 20:30: later, its 20:30 event is on or over; earlier, the event that is on
 *   began yesterday;
 * - `show` (a label) filters the made-up events. The other settings are each widget's own.
 *
 * `wall`, `events` and `show` hold for this one drawing: a resize, an alarm, a tap on the label button or
 * opening the app or an Edit screen draws the calendar again, and another background can drop the wall. So
 * send them with each screenshot.
 *
 * `adb shell am broadcast -n dev.roelstevens.rsvp.debug/dev.roelstevens.rsvp.TestWidgetReceiver
 * --es style classic --ei background 40 --es wall "'#FFFFFF'" --es events mockup`
 */
class TestWidgetReceiver : BroadcastReceiver() {

    // On the drawing thread, so that a signal or alarm never draws at the same time
    override fun onReceive(context: Context, intent: Intent) = drawInBackground { draw(context, intent) }

    private fun draw(context: Context, intent: Intent) {
        val started = SystemClock.elapsedRealtime()
        val store = SettingsStore(preferences(context))
        val manager = AppWidgetManager.getInstance(context)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = dayOf(now, zone)
        val events = intent.getStringExtra("events")
        val madeUp = MadeUp(today, now, zone)
        val data = when (events) {
            null -> CalendarWidgetProvider.read(context, now, zone, MAX_DAYS)
            "none" -> madeUp.data(emptyList())
            "many" -> madeUp.data(madeUp.many())
            "long" -> madeUp.data(madeUp.long())
            "crowd" -> madeUp.data(madeUp.crowd())
            "today" -> madeUp.data(madeUp.today())
            "colors" -> madeUp.data(madeUp.colors())
            "ranges" -> madeUp.data(madeUp.ranges())
            "mockup" -> madeUp.data(madeUp.mockup())
            else -> throw IllegalArgumentException("Unknown events: $events. See the list above this class")
        }
        val loadMillis = SystemClock.elapsedRealtime() - started
        val place = intent.getStringExtra("place")
        if (place != null && place != "left" && place != "right") {
            throw IllegalArgumentException("Unknown place: $place. See the list above this class")
        }
        val length = intent.getIntExtra("length", -1)
        if (length != -1 && length != 0 && length != 1) {
            throw IllegalArgumentException("Unknown length: $length. See the list above this class")
        }
        for (id in CalendarWidgetProvider.placed(context, manager)) {
            val drawStarted = SystemClock.elapsedRealtime()
            val saved = store.settings(id)
            val style = intent.getStringExtra("style")?.let { WidgetStyle.valueOf(it.uppercase()) } ?: saved.look.style
            val look = Look(
                style,
                intent.getIntExtra("background", saved.look.background),
                intent.getIntExtra("space", saved.look.space),
                intent.getIntExtra("day", saved.look.daySpace),
                intent.getIntExtra("text", saved.look.eventText),
                intent.getIntExtra("date", saved.look.dateText),
            )
            val time = saved.time.copy(
                right = if (place == null) saved.time.right else place == "right",
                length = if (length < 0) saved.time.length else length == 1,
            )
            store.save(id, saved.copy(look = look, time = time))
            val (widget, loaded) = if (events == null) {
                loadWidget(store, data, id, now, zone)
            } else {
                val settings = store.settings(id)
                    .copy(calendars = madeUp.calendars.map { it.id }.toSet(), show = intent.getStringExtra("show"))
                val loaded = loadedContent(data, settings, madeUp.labels, now, zone, LabelNames())
                DrawnWidget(id, settings, loaded.filter) to loaded
            }
            val drawing = CalendarWidgetProvider.drawing(context, manager, id, loaded.content, widget, today) { views ->
                intent.getStringExtra("wall")?.let {
                    val color = if (it == "none") Color.TRANSPARENT else Color.parseColor(it)
                    views.setInt(android.R.id.background, "setBackgroundColor", color)
                }
            }
            manager.updateAppWidget(id, drawing.views)
            CalendarWidgetProvider.onDrawn?.invoke(id, drawing.views)
            val millis = loadMillis + SystemClock.elapsedRealtime() - drawStarted
            CalendarWidgetProvider.log(id, look, drawing, millis)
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
    private val indigo = 0xFF3F51B5.toInt()
    private var nextId = 0L

    /** Your own calendar, one with two labels, one of others and two without a label. */
    val calendars = listOf("Own", "Work", "Others", "Birthdays", "Sports").mapIndexed { index, name ->
        PhoneCalendar(index + 1L, name, "made up", synced = true, owned = index == 0)
    }
    val labels = mapOf(2L to setOf(ME, "Work"), 3L to setOf("Others"))

    fun data(events: List<CalendarEvent>) = CalendarData(true, calendars, events)

    private fun at(day: Long, hour: Int, minute: Int = 0): Long =
        today.plusDays(day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun timed(
        title: String,
        color: Int,
        begin: Long,
        end: Long,
        location: String? = null,
        calendar: Long = 1,
        invited: Boolean = false,
    ) = CalendarEvent(
        ++nextId, calendar, "Made up", title, color, begin, end, allDay = false, invited = invited,
        location = location,
    )

    /** An all-day event from day [first] to day [last], stored in UTC with an exclusive end. */
    private fun allDay(
        title: String,
        color: Int,
        first: Long,
        last: Long = first,
        location: String? = null,
        calendar: Long = 1,
    ): CalendarEvent {
        fun utc(day: Long) = today.plusDays(day).toEpochDay() * 86_400_000
        return CalendarEvent(
            ++nextId, calendar, "Made up", title, color, utc(first), utc(last + 1), allDay = true,
            location = location,
        )
    }

    fun mockup() = listOf(
        allDay("Wegwerkzaamheden A2", green, -29, 3, location = "Knooppunt Voorbeeld", calendar = 3),
        timed("Sterren kijken", lilac, at(-1, 23), at(1, 1), calendar = 5),
        // Listed only with ended events on, and from 01:00
        timed("Tandarts", blue, now - 7_200_000, now - 3_600_000),
        timed(
            "Pizza-avond", blue, now - 3_600_000, now + 5_400_000,
            location = "Proeflokaal De Verzonnen Haven, Voorbeeldstraat 123, 1234 AB Nergenshuizen, Nederland",
        ),
        allDay("Klusdag plafond", red, 1, location = "Schuur"),
        allDay("Vrije dag", red, 1, calendar = 4),
        timed("Wandelen", blue, at(1, 8, 30), at(1, 10)),
        timed("Borrel", grey, at(1, 17), at(1, 18), calendar = 2, invited = true),
        timed("Conferentie", indigo, at(2, 7), at(2, 17), calendar = 2),
        timed("Wandelen", blue, at(3, 8, 30), at(3, 10)),
        timed("Muziekles", lilac, at(3, 19), at(3, 20), calendar = 5),
        timed("Kapper", green, at(4, 11), at(4, 12)),
        // A long title with a location, for the time on the right
        timed("Cadeau kopen voor het feestje van zaterdag", red, at(1, 14), at(1, 15), location = "Harbour Street 12"),
    )

    /** The design's events of today, one on now for 15 more minutes. */
    fun today() = listOf(
        allDay("Wegwerkzaamheden A2", green, 0),
        timed("Pizza-avond", blue, now - 3_600_000, now + 900_000),
        timed("Cadeau kopen voor het feestje van zaterdag", red, at(0, 20, 30), at(0, 21)),
        timed("Sterren kijken", lilac, at(0, 23), at(0, 23, 15)),
        timed("Vuilnis buiten zetten", grey, at(0, 23, 30), at(0, 23, 45)),
    )

    /** White, black, Metro's blue and Ticket's paper, today and tomorrow. */
    fun colors() = listOf(0L, 1L).flatMap { day ->
        listOf(
            "Wit" to 0xFFFFFFFF, "Zwart" to 0xFF000000, "Blauw" to 0xFF0050EF, "Papier" to 0xFFFBFBFE,
        ).map { (name, color) -> allDay(name, color.toInt(), day) }
    }

    /** A night and a holiday that start later: each row names its last day. */
    fun ranges() = listOf(timed("Nachtdienst", lilac, at(2, 23), at(3, 1)), allDay("Vakantie", green, 3, 6))

    /** 40 events under 28 headings: 14 ranges that are on, then 14 days. */
    fun many() = (1L..14L).map { allDay("Project $it", green, -it, it) } +
        (0 until 26).map { allDay("Een afspraak met een lange titel $it", blue, 1L + it % 14) }

    /** 100 events over 14 days, no two with the same title or place, both long. */
    fun crowd() = (0 until 100).map { index ->
        allDay(
            "Afspraak $index: samen de schuur opruimen en daarna pizza eten met de hele buurt",
            green, index.toLong() % 14,
            location = "Proeflokaal $index, Voorbeeldstraat ${index + 1}, 1234 AB Nergenshuizen, Nederland",
        )
    }

    /**
     * 100 events whose title, location and calendar name go through [cutText] at full length, with a letter
     * that takes 3 bytes in UTF-8, the most per character: the largest update Android can get.
     */
    fun long(): List<CalendarEvent> {
        val text = cutText("あ".repeat(MAX_TEXT + 50))
        return (0 until 100).map { index ->
            allDay(text, green, index.toLong() % 14, location = text).copy(calendarName = text)
        }
    }
}
