package dev.roelstevens.rsvp

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

const val ACTION_OPEN_EVENT = "dev.roelstevens.rsvp.OPEN_EVENT"
const val EXTRA_EVENT_ID = "eventId"

/** The widget as drawn, the number of events in it, and when to draw it again (null: only on a new signal). */
class WidgetDrawing(val views: RemoteViews, val events: Int, val nextChange: Long?)

/** Draws the widget: today's date above the coming events, or above the reason there are none. */
fun drawWidget(context: Context, now: Long, zone: ZoneId): WidgetDrawing {
    val pattern = DateFormat.getBestDateTimePattern(context.resources.configuration.locales[0], "EEEdMMM")
    val views = RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setCharSequence(R.id.date, "setFormat12Hour", pattern)
        setCharSequence(R.id.date, "setFormat24Hour", pattern)
        setOnClickPendingIntent(R.id.date_tap, activity(context, OpenCalendarActivity::class.java))
    }

    fun message(text: Int, opens: Class<*>, nextChange: Long?): WidgetDrawing {
        views.setViewVisibility(R.id.list, View.GONE)
        views.setViewVisibility(R.id.message, View.VISIBLE)
        views.setTextViewText(R.id.message, context.getText(text))
        views.setOnClickPendingIntent(R.id.message, activity(context, opens))
        return WidgetDrawing(views, 0, nextChange)
    }

    if (!hasCalendarAccess(context)) return message(R.string.needs_access, MainActivity::class.java, null)
    val picked = pickedCalendars(context)
    if (picked.isEmpty()) return message(R.string.pick_calendars, MainActivity::class.java, null)
    val events = readEvents(context, now, zone) ?: return message(
        R.string.cannot_read,
        MainActivity::class.java,
        agenda(emptyList(), picked, now, zone).nextChange,
    )
    val agenda = agenda(events, picked, now, zone)
    if (agenda.sections.isEmpty()) {
        val calendars = readCalendars(context)
            ?: return message(R.string.cannot_read, MainActivity::class.java, agenda.nextChange)
        // The IDs of the picked calendars change when their account is added again
        return if (calendars.none { it.id in picked }) {
            message(R.string.pick_calendars, MainActivity::class.java, agenda.nextChange)
        } else {
            message(R.string.no_events, OpenCalendarActivity::class.java, agenda.nextChange)
        }
    }

    views.setViewVisibility(R.id.message, View.GONE)
    views.setViewVisibility(R.id.list, View.VISIBLE)
    views.setRemoteAdapter(R.id.list, AgendaItems(context, agenda, pattern).build())
    // Mutable, so that each row can fill in its event
    val openEvent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, OpenCalendarActivity::class.java).setAction(ACTION_OPEN_EVENT),
        PendingIntent.FLAG_MUTABLE,
    )
    views.setPendingIntentTemplate(R.id.list, openEvent)
    return WidgetDrawing(views, agenda.sections.sumOf { it.events.size }, agenda.nextChange)
}

private fun activity(context: Context, opens: Class<*>): PendingIntent =
    PendingIntent.getActivity(context, 0, Intent(context, opens), PendingIntent.FLAG_IMMUTABLE)

/** The list's headings and event rows. */
private class AgendaItems(
    private val context: Context,
    private val agenda: Agenda,
    datePattern: String,
) {
    private val dates = DateTimeFormatter.ofPattern(datePattern, context.resources.configuration.locales[0])
    private val times = DateFormat.getTimeFormat(context)

    fun build(): RemoteViews.RemoteCollectionItems {
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2)
        for (section in agenda.sections) {
            // Headings have negative IDs, so that they never match an event's
            val headingId = -(section.firstDay.toEpochDay() * 100_000 + section.lastDay.toEpochDay())
            items.addItem(headingId, heading(section))
            for (item in section.events) {
                val id = (item.event.id shl 32) + item.event.begin / 60_000
                items.addItem(id, row(item, today = section.pinned || section.firstDay == agenda.today))
            }
        }
        return items.build()
    }

    private fun date(day: LocalDate): String = day.format(dates)

    private fun heading(section: AgendaSection): RemoteViews {
        val text = when {
            section.pinned -> context.getString(R.string.range, date(section.firstDay), date(section.lastDay))
            section.firstDay == agenda.today -> context.getString(R.string.today)
            section.firstDay == agenda.today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> date(section.firstDay)
        }
        return RemoteViews(context.packageName, R.layout.widget_heading).apply {
            setTextViewText(R.id.heading, text)
        }
    }

    private fun row(item: AgendaEvent, today: Boolean): RemoteViews {
        val event = item.event
        val title = event.title.ifBlank { context.getString(R.string.no_title) }
        var time = if (event.allDay) {
            context.getString(R.string.all_day)
        } else {
            context.getString(R.string.range, times.format(Date(event.begin)), times.format(Date(event.end)))
        }
        item.until?.let { time += context.getString(R.string.until, date(it)) }
        val description = listOfNotNull(
            title,
            time,
            context.getString(R.string.now).takeIf { item.onNow },
            event.calendarName,
            context.getString(R.string.opens_google_calendar),
        ).joinToString(", ")
        // The calendar storage can hand out a colour without an alpha value
        val color = event.color or 0xFF000000.toInt()

        return RemoteViews(context.packageName, R.layout.widget_event).apply {
            setImageViewResource(R.id.card_fill, if (today) R.drawable.card_today else R.drawable.card_other)
            setInt(R.id.card_border, "setColorFilter", color)
            setInt(R.id.pill, "setColorFilter", color)
            setTextViewText(R.id.time, if (item.onNow) withNowChip(time) else time)
            setTextViewText(R.id.title, title)
            setContentDescription(R.id.card, description)
            setOnClickFillInIntent(
                R.id.card,
                Intent()
                    .putExtra(EXTRA_EVENT_ID, event.id)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end),
            )
        }
    }

    /** Puts "Now" after the time, as part of the same text, so that it wraps with large text. */
    private fun withNowChip(time: String): CharSequence {
        val text = SpannableStringBuilder(time).append("  ")
        val start = text.length
        // Non-breaking spaces keep the chip's padding with the word
        text.append('\u00A0').append(context.getString(R.string.now)).append('\u00A0')
        listOf(
            BackgroundColorSpan(context.getColor(R.color.now_chip)),
            ForegroundColorSpan(context.getColor(R.color.now_chip_text)),
            RelativeSizeSpan(0.9f),
        ).forEach { text.setSpan(it, start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return text
    }
}
