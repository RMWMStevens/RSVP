package dev.roelstevens.rsvp

import java.time.ZoneId

// What one widget shows, from what was read and its settings. Plain Kotlin, so unit tests can run it.

/** Why a widget has no events to list. */
enum class Reason { NEEDS_ACCESS, PICK_CALENDARS, CANNOT_READ, NO_EVENTS }

/** What the widget shows: the coming events, or a message. */
sealed interface WidgetContent {
    data class Events(val agenda: Agenda, val zone: ZoneId) : WidgetContent

    /** [days] and [label], the filter that is on, are what a message about no events names. */
    data class Message(val reason: Reason, val days: Int = 0, val label: String? = null) : WidgetContent
}

/**
 * One read of the phone's calendar storage, for all widgets. A list is null when the storage did not answer;
 * without [access] nothing was read.
 */
class CalendarData(val access: Boolean, val calendars: List<PhoneCalendar>?, val events: List<CalendarEvent>?)

/** [nextChange] is when to look again, null for only on a new signal. */
class LoadedContent(val content: WidgetContent, val filter: Filter, val nextChange: Long?)

/** The placed widget to draw: its ID, settings and filter. */
class DrawnWidget(val id: Int, val settings: WidgetSettings, val filter: Filter)

/**
 * Returns the widget [id] and what it shows at [now]. A label that no calendar on the phone has anymore is
 * switched off.
 */
fun loadWidget(
    store: SettingsStore,
    data: CalendarData,
    id: Int,
    now: Long,
    zone: ZoneId,
): Pair<DrawnWidget, LoadedContent> {
    val settings = store.settings(id)
    val loaded = loadedContent(data, settings, store.labels(id), now, zone, store.names(id))
    if (data.calendars != null && settings.show != loaded.filter.shown) store.setShow(id, null)
    return DrawnWidget(id, settings, loaded.filter) to loaded
}

/**
 * Returns what a widget with [settings] shows at [now], with the labels [picked] for its calendars: the coming
 * events, or the reason there are none.
 */
fun loadedContent(
    data: CalendarData,
    settings: WidgetSettings,
    picked: Map<Long, Set<String>>,
    now: Long,
    zone: ZoneId,
    names: LabelNames = LabelNames(),
): LoadedContent {
    val ticked = settings.calendars
    val calendars = data.calendars
    // Without the calendars no label is known, so the filter stays as it is
    val filter = calendars?.let { filterOf(it, ticked, picked, settings.show, names) }
        ?: Filter(emptyList(), null, me = names.me, all = names.all)
    // With the time on the right only the "Time left" switch turns the redraw each minute on
    val timeLeft = if (settings.time.right) settings.time.left else settings.time.automatic || settings.time.left
    val options = AgendaOptions(
        days = settings.days,
        ended = settings.ended,
        allDay = settings.allDay,
        invites = settings.invites,
        timeLeft = timeLeft,
    )

    fun message(reason: Reason, nextChange: Long?) =
        LoadedContent(WidgetContent.Message(reason, settings.days, filter.shown), filter, nextChange)

    if (!data.access) return message(Reason.NEEDS_ACCESS, null)
    if (ticked.isEmpty()) return message(Reason.PICK_CALENDARS, null)
    val events = data.events
    if (events == null || calendars == null) {
        // The storage did not answer: look again soon, not only at the next change of an empty list
        val nextChange = agenda(emptyList(), ticked, now, zone, options).nextChange
        return message(Reason.CANNOT_READ, minOf(nextChange, now + RETRY_MILLIS))
    }
    val agenda = agenda(events, shownCalendars(calendars, ticked, picked, filter), now, zone, options)
    if (agenda.sections.isEmpty()) {
        // The IDs of the picked calendars change when their account is added again
        val gone = calendars.none { it.tickedIn(ticked) }
        return message(if (gone) Reason.PICK_CALENDARS else Reason.NO_EVENTS, agenda.nextChange)
    }
    return LoadedContent(WidgetContent.Events(agenda, zone), filter, agenda.nextChange)
}
