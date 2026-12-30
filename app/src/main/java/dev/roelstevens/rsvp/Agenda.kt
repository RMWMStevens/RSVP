package dev.roelstevens.rsvp

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

// What the widget lists. Plain Kotlin, so unit tests can run it without a phone.

/** How many days after today are listed, unless a widget is set otherwise. */
const val DAYS_AHEAD = 14

private const val MAX_EVENTS = 100

private const val MINUTE = 60_000L

private const val DAY_MILLIS = 86_400_000L

private const val DAY_MINUTES = 24 * 60

/** The longest time left that is shown: 23h59m. */
private const val MAX_MINUTES_LEFT = DAY_MINUTES - 1

/** One occurrence of an event, as the calendar storage has it. */
data class CalendarEvent(
    val id: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val color: Int,
    val begin: Long,
    /** The first moment after the event. */
    val end: Long,
    /** [begin] and [end] of an all-day event are midnights in UTC, whatever the phone's zone. */
    val allDay: Boolean,
    val declined: Boolean = false,
    /** An invitation without an answer. */
    val invited: Boolean = false,
    val cancelled: Boolean = false,
    /** On one line, see [locationText]. Null when the event has none. */
    val location: String? = null,
)

/** Returns a stored location on one line, with ", " for its line breaks, or null when there is none. */
fun locationText(stored: String?): String? =
    // A line can end in a comma already: without the trim there would be two
    stored.orEmpty().lines().map { line -> line.trimStart().trimEnd { it == ',' || it.isWhitespace() } }
        .filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }

/** Returns what TalkBack reads for an event's row. */
fun rowDescription(
    title: String,
    time: String,
    label: String?,
    location: String?,
    calendar: String,
    opens: String,
): String = listOfNotNull(title, time, label, location, calendar, opens).joinToString(", ")

/** The most characters a title, location or calendar name keeps: a longer text can break the update to the home screen. */
const val MAX_TEXT = 50

/** Returns [text] cut to [MAX_TEXT] characters with "…" when it was longer. Never splits a surrogate pair. */
fun cutText(text: String): String {
    if (text.length <= MAX_TEXT) return text
    val end = if (text[MAX_TEXT - 1].isHighSurrogate()) MAX_TEXT - 1 else MAX_TEXT
    return text.substring(0, end) + "…"
}

/**
 * An event in the list. [until] is its last day, for an event of several days that has not started.
 * [minutesLeft] counts to the end of a timed event that is on, when that is under 24 hours away and the
 * widget shows the time left. [ended] is an event that ended today and stays listed.
 */
data class AgendaEvent(
    val event: CalendarEvent,
    val onNow: Boolean,
    val until: LocalDate?,
    val minutesLeft: Int?,
    val ended: Boolean = false,
)

/**
 * Returns what is left of today, for the today widget: all-day events first, then by start and title. An
 * event of several days has its last day in [AgendaEvent.until], because no heading says it there.
 */
fun todayEvents(agenda: Agenda): List<AgendaEvent> = agenda.sections
    // The pinned sections hold the events of several days that are on today
    .filter { it.pinned || it.firstDay == agenda.today }
    .flatMap { section ->
        if (section.pinned) section.events.map { it.copy(until = section.lastDay) } else section.events
    }
    .sortedWith(
        compareBy<AgendaEvent>({ !it.event.allDay }, { it.event.begin })
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.event.title },
    )

/** What an event's row shows for its time: [time], then [label] on the style's colour. Each can be null. */
data class RowTime(val time: String?, val label: String?)

/**
 * Returns what a row shows of its time. [time] is the event's full time, [start] and [endOnly] its start and
 * end alone, [label] its time left, "Now" or "Ended". With the Automatic [setting] a [narrow] row shows only
 * the time left of an event that has one, and a row of [oneLine] shows one thing: [allDay], the label or
 * [start]. Else only what is switched on shows, whatever the row's width.
 */
fun rowTime(
    item: AgendaEvent,
    time: String,
    start: String,
    allDay: String,
    label: String?,
    narrow: Boolean,
    oneLine: Boolean,
    setting: TimeSetting,
    endOnly: String,
): RowTime = when {
    !setting.automatic -> RowTime(
        when {
            item.event.allDay -> time.takeIf { setting.start || setting.end }
            setting.start && setting.end -> time
            setting.start -> start
            setting.end -> endOnly
            else -> null
        },
        // "Ended" says what the card's colour alone would
        label.takeIf { setting.left || item.ended },
    )
    (oneLine || narrow) && item.minutesLeft != null -> RowTime(null, label)
    !oneLine -> RowTime(time, label)
    item.ended -> RowTime(null, label)
    // An event on now with 24 hours or more left counts as all day
    item.event.allDay || item.onNow -> RowTime(allDay, null)
    else -> RowTime(start, null)
}

/**
 * Returns how long [event] takes, in the short form the right side shows in brackets: "(45m)", "(1h)",
 * "(1h30m)", or from a day "(1d2h)". Null when none shows: an event of no minutes, or an all-day event of one
 * day. An all-day event counts its days; a timed event its real minutes from begin to end. [underAnHour],
 * [hours], [hoursMinutes], [days] and [daysHours] are the formats, each with the number(s) to fill in.
 */
fun eventLength(
    event: CalendarEvent,
    underAnHour: String,
    hours: String,
    hoursMinutes: String,
    days: String,
    daysHours: String,
): String? {
    if (event.allDay) {
        val dayCount = (event.end - event.begin) / DAY_MILLIS
        return if (dayCount > 1) days.format(dayCount) else null
    }
    val minutes = (event.end - event.begin) / MINUTE
    if (minutes <= 0) return null
    if (minutes < 60) return underAnHour.format(minutes)
    if (minutes < DAY_MINUTES) {
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0L) hours.format(h) else hoursMinutes.format(h, m)
    }
    val d = minutes / DAY_MINUTES
    val h = (minutes % DAY_MINUTES) / 60
    return if (h == 0L) days.format(d) else daysHours.format(d, h)
}

/**
 * Returns what a row shows of its time with the time on the right: the start, with [length] its length when
 * [setting] has it on, or "All day". An event that is on shows its time left in [label] instead, when the
 * switch is on; with 24 hours or more left it counts as all day. An event that ended today says so in [label].
 */
fun rowTimeRight(
    item: AgendaEvent,
    start: String,
    allDay: String,
    label: String?,
    length: String?,
    setting: TimeSetting,
): RowTime {
    val withLength = if (setting.length) length?.let { " $it" }.orEmpty() else ""
    return when {
        item.ended -> RowTime(null, label)
        item.event.allDay -> RowTime(allDay + withLength, null)
        item.onNow && setting.left && item.minutesLeft != null -> RowTime(null, label)
        // An event on now with 24 hours or more left counts as all day
        item.onNow && setting.left -> RowTime(allDay, null)
        else -> RowTime(start + withLength, null)
    }
}

/**
 * Returns the lines of the time column, for a style that puts the time beside the title: none when nothing of
 * the time shows, [allDay], or the start and the end. [start], [end] and [endOnly] are as in [rowTime].
 * [until] names the last day of an event of several days that has not started.
 */
fun timeColumn(
    event: CalendarEvent,
    setting: TimeSetting,
    allDay: String,
    start: String,
    end: String,
    endOnly: String,
    until: String?,
): List<String> {
    val showStart = setting.automatic || setting.start
    val showEnd = setting.automatic || setting.end
    return when {
        event.allDay -> if (showStart || showEnd) listOfNotNull(allDay, until) else emptyList()
        showStart && showEnd -> listOfNotNull(start, end, until)
        showStart -> listOf(start)
        // Two short lines in the column, where [endOnly] would be one long one. The day comes first: a time on
        // the first line reads as the start
        showEnd -> if (until == null) listOf(endOnly) else listOf(until, end)
        else -> emptyList()
    }
}

/** Returns [underAnHour] with the minutes, or [fromAnHour] with the hours and minutes, filled in. */
fun timeLeftText(minutes: Int, underAnHour: String, fromAnHour: String): String =
    if (minutes < 60) underAnHour.format(minutes) else fromAnHour.format(minutes / 60, minutes % 60)

/**
 * One heading and the events under it. A [pinned] section holds events of several days that are on,
 * under their date range; any other section is one day, with [lastDay] equal to [firstDay].
 */
data class AgendaSection(
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val pinned: Boolean,
    val events: List<AgendaEvent>,
)

/**
 * Splits [sections] for the two lists of a wide widget: the pinned ones and the first day with events on the
 * left, every later day on the right.
 */
fun twoLists(sections: List<AgendaSection>): Pair<List<AgendaSection>, List<AgendaSection>> {
    // Pinned sections come first
    val firstDay = sections.indexOfFirst { !it.pinned }
    val left = if (firstDay < 0) sections.size else firstDay + 1
    return sections.take(left) to sections.drop(left)
}

/** [nextChange] is the first moment at which the list can look different. */
data class Agenda(val today: LocalDate, val sections: List<AgendaSection>, val nextChange: Long)

/** An event with its days and its start and end on the phone's clock. */
private class Placed(
    val event: CalendarEvent,
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val start: Long,
    val end: Long,
)

private data class Heading(val firstDay: LocalDate, val lastDay: LocalDate, val pinned: Boolean)

fun dayOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

fun midnight(day: LocalDate, zone: ZoneId): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

/** Returns when to redraw: at [change], or at [other] when that is still to come and earlier. Null for never. */
fun nextRedraw(change: Long?, other: Long, now: Long): Long? =
    listOfNotNull(change, other.takeIf { it > now }).minOrNull()

private fun place(event: CalendarEvent, zone: ZoneId): Placed {
    val storageZone = if (event.allDay) ZoneOffset.UTC else zone
    val firstDay = dayOf(event.begin, storageZone)
    // The last moment of the event, so that an end at 00:00 does not count for the next day
    val lastDay = maxOf(firstDay, dayOf(event.end - 1, storageZone))
    return if (event.allDay) {
        Placed(event, firstDay, lastDay, midnight(firstDay, zone), midnight(lastDay.plusDays(1), zone))
    } else {
        Placed(event, firstDay, lastDay, event.begin, event.end)
    }
}

/** The whole minutes until the end of [placed], rounded up, so never 0 before the end. */
private fun minutesToEnd(placed: Placed, now: Long): Long = (placed.end - now + MINUTE - 1) / MINUTE

/** Returns the time left of a timed event that is on, or null when none is shown for it. */
private fun minutesLeft(placed: Placed, now: Long): Int? {
    if (placed.event.allDay || placed.start > now) return null
    return minutesToEnd(placed, now).takeIf { it <= MAX_MINUTES_LEFT }?.toInt()
}

/** Returns when the time left of [placed] first shows or next changes, or null when it never does. */
private fun nextMinute(placed: Placed, now: Long): Long? {
    if (placed.event.allDay || placed.start > now) return null
    val minutes = minOf(minutesToEnd(placed, now), MAX_MINUTES_LEFT + 1L)
    return placed.end - (minutes - 1) * MINUTE
}

/** What a widget lists besides the calendars: see [WidgetSettings]. */
data class AgendaOptions(
    val days: Int = DAYS_AHEAD,
    val ended: Boolean = false,
    val allDay: Boolean = true,
    val invites: Boolean = true,
    /** Whether a row shows the time left, which changes each minute. */
    val timeLeft: Boolean = true,
)

/**
 * Returns the list at [now]: events of the [picked] calendars that have not ended, and with
 * [AgendaOptions.ended] those that ended today.
 */
fun agenda(
    events: List<CalendarEvent>,
    picked: Set<Long>,
    now: Long,
    zone: ZoneId,
    options: AgendaOptions = AgendaOptions(),
): Agenda {
    val today = dayOf(now, zone)
    val lastListedDay = today.plusDays(options.days.toLong())
    val dayStart = midnight(today, zone)
    val listed = events
        .filter { it.calendarId in picked && !it.declined && !it.cancelled }
        .filter { (options.allDay || !it.allDay) && (options.invites || !it.invited) }
        .map { place(it, zone) }
        .filter { it.end > now || (options.ended && it.end > dayStart) }
    val open = listed.filter { it.end > now }

    fun heading(placed: Placed): Heading {
        // An ended event stands under today, also one that began yesterday
        if (placed.end <= now) return Heading(today, today, false)
        val pinned = placed.lastDay > placed.firstDay && placed.firstDay <= today
        return Heading(placed.firstDay, if (pinned) placed.lastDay else placed.firstDay, pinned)
    }

    val order = compareBy<Pair<Heading, Placed>>(
        { !it.first.pinned },
        { it.first.firstDay },
        { it.first.lastDay },
        { !it.second.event.allDay },
        { it.second.start },
    ).thenBy(String.CASE_INSENSITIVE_ORDER) { it.second.event.title }

    val sections = listed
        .filter { it.firstDay <= lastListedDay }
        .map { heading(it) to it }
        .sortedWith(order)
        .take(MAX_EVENTS)
        .groupBy({ it.first }, { it.second })
        .map { (heading, placed) ->
            AgendaSection(
                heading.firstDay,
                heading.lastDay,
                heading.pinned,
                placed.map {
                    val ended = it.end <= now
                    val until = it.lastDay.takeIf { last -> !heading.pinned && !ended && last > it.firstDay }
                    AgendaEvent(
                        it.event,
                        onNow = !ended && it.start <= now,
                        until = until,
                        // Without the minute redraw a number would go stale in what TalkBack reads
                        minutesLeft = if (ended || !options.timeLeft) null else minutesLeft(it, now),
                        ended = ended,
                    )
                },
            )
        }

    val changes = open.flatMap {
        listOfNotNull(it.start, it.end, if (options.timeLeft) nextMinute(it, now) else null)
    } + midnight(today.plusDays(1), zone)
    return Agenda(today, sections, changes.filter { it > now }.min())
}
