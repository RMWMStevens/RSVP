package dev.roelstevens.rsvp

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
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
import kotlin.math.roundToInt

private const val ACTION_OPEN_ROW = "dev.roelstevens.rsvp.OPEN_ROW"

/** A row's event. A row without one opens a day. */
const val EXTRA_EVENT_ID = "eventId"

/** The time of the day that a row without an event opens. Without it: today. */
const val EXTRA_TIME = "time"

/** What the widget shows: the coming events, or a message. */
sealed interface WidgetContent {
    data class Events(val agenda: Agenda, val zone: ZoneId) : WidgetContent

    /** Why there are no events, and the screen a tap on it opens. */
    data class Message(val text: Int, val opens: Class<*>) : WidgetContent
}

/** [nextChange] is when to look again, null for only on a new signal. */
class LoadedContent(val content: WidgetContent, val nextChange: Long?)

/** The widget as drawn, and the size of the images drawn for it. */
class WidgetDrawing(val views: RemoteViews, val imageBytes: Int)

/** Returns what the widget has to say at [now]: the coming events, or the reason there are none. */
fun loadContent(context: Context, now: Long, zone: ZoneId): LoadedContent {
    fun message(text: Int, opens: Class<*>, nextChange: Long?) =
        LoadedContent(WidgetContent.Message(text, opens), nextChange)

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
    return LoadedContent(WidgetContent.Events(agenda, zone), agenda.nextChange)
}

/**
 * Returns the widget's layout at [background] percent, with or without a text shadow, and without the
 * header when it is [low].
 */
private fun widgetLayout(background: Int, low: Boolean): Int = if (hasShadow(background)) {
    if (low) R.layout.calendar_widget_low else R.layout.calendar_widget
} else {
    if (low) R.layout.calendar_widget_low_plain else R.layout.calendar_widget_plain
}

/**
 * Draws a widget of [size]: [content] in [look], under the date of [today] unless the widget is low. It
 * reads no settings or calendars, so the debug build can draw made-up events.
 */
fun drawWidget(context: Context, content: WidgetContent, look: Look, today: LocalDate, size: WidgetSize): WidgetDrawing =
    WidgetPainter(context, look, size).widget(content, today)

private class WidgetPainter(private val context: Context, private val look: Look, private val size: WidgetSize) {
    private val style = look.style
    private val shadow = hasShadow(look.background)
    private val locale = context.resources.configuration.locales[0]
    private val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    private val dates = DateTimeFormatter.ofPattern(pattern, locale)
    private val times = DateFormat.getTimeFormat(context)
    private var imageBytes = 0

    fun widget(content: WidgetContent, today: LocalDate): WidgetDrawing {
        val views = layout(widgetLayout(look.background, size.low))
        // A widget can be drawn over the one before it: every part is set, also the hidden ones
        views.show(R.id.background_image, look.background > 0)
        views.setInt(R.id.background_image, "setImageAlpha", alphaOf(look.background))
        // The free space
        views.setOnClickPendingIntent(R.id.widget, activity(OpenCalendarActivity::class.java))
        if (!size.low) header(views, today)
        views.show(R.id.list, content is WidgetContent.Events)
        views.show(R.id.message, content is WidgetContent.Message)
        when (content) {
            is WidgetContent.Message -> {
                views.setTextViewText(R.id.message, context.getText(content.text))
                views.setOnClickPendingIntent(R.id.message, activity(content.opens))
            }
            is WidgetContent.Events -> list(views, content.agenda, content.zone)
        }
        return WidgetDrawing(views, imageBytes)
    }

    private fun header(views: RemoteViews, today: LocalDate) {
        views.show(R.id.date, !style.drawnText)
        views.show(R.id.date_image, style.drawnText)
        views.show(R.id.header_line, style.headerLine)
        views.setCharSequence(R.id.date, "setFormat12Hour", pattern)
        views.setCharSequence(R.id.date, "setFormat24Hour", pattern)
        views.setOnClickPendingIntent(R.id.date_tap, activity(OpenCalendarActivity::class.java))
        views.setOnClickPendingIntent(R.id.refresh, CalendarWidgetProvider.refreshIntent(context))
        views.setImageViewResource(R.id.refresh_icon, if (shadow) R.drawable.refresh_outlined else R.drawable.refresh)
        // A ring from a refresh that was cut short must not stay
        views.show(R.id.refresh_icon, true)
        views.show(R.id.refresh_ring, false)
        if (!style.drawnText) return
        val text = date(today)
        // The refresh button takes 56 dp, the header's padding 8 after the image's margins, and the TalkBack
        // image after the date 1
        val image = image(text, 23f, 0.01f, TEXT, size.widthDp - 65, DATE_HALO)
        views.setImageViewBitmap(R.id.date_image, image)
        views.setContentDescription(R.id.date_image, text)
    }

    private fun list(views: RemoteViews, agenda: Agenda, zone: ZoneId) {
        // Five: the heading and event layouts with a shadow and without, so a change of look fits the list,
        // and the space after the last row
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(5)
        for (section in agenda.sections) {
            // Headings have negative IDs, so that they never match an event's
            val headingId = -(section.firstDay.toEpochDay() * 100_000 + section.lastDay.toEpochDay())
            items.addItem(headingId, heading(section, agenda.today, zone))
            for (item in section.events) {
                val id = (item.event.id shl 32) + item.event.begin / 60_000
                items.addItem(id, row(item, today = section.pinned || section.firstDay == agenda.today))
            }
        }
        // No heading or event gets this ID
        items.addItem(Long.MIN_VALUE, layout(R.layout.widget_end).apply { setOnClickFillInIntent(R.id.row, Intent()) })
        views.setRemoteAdapter(R.id.list, items.build())
        // Mutable, so that each row can fill in its event or day
        val openRow = PendingIntent.getActivity(
            context,
            0,
            Intent(context, OpenCalendarActivity::class.java).setAction(ACTION_OPEN_ROW),
            PendingIntent.FLAG_MUTABLE,
        )
        views.setPendingIntentTemplate(R.id.list, openRow)
    }

    private fun heading(section: AgendaSection, today: LocalDate, zone: ZoneId): RemoteViews {
        val text = when {
            section.pinned -> context.getString(R.string.range, date(section.firstDay), date(section.lastDay))
            section.firstDay == today -> context.getString(R.string.today)
            section.firstDay == today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> date(section.firstDay)
        }
        val views = layout(if (shadow) R.layout.widget_heading else R.layout.widget_heading_plain)
        views.show(R.id.heading_text, !style.drawnText)
        views.show(R.id.heading_image, style.drawnText)
        views.show(R.id.heading_line, style.headingLine != 0)
        views.setInt(R.id.heading_line, "setBackgroundColor", style.headingLine)
        if (style.drawnText) {
            // 18 dp from both edges of the widget
            val image = image(text.uppercase(locale), 12f, 0.12f, HEADING_TEXT, size.widthDp - 36)
            views.setImageViewBitmap(R.id.heading_image, image)
            views.setContentDescription(R.id.heading_image, text)
        } else {
            views.setTextViewText(R.id.heading_text, text)
            views.setTextColor(R.id.heading_text, HEADING_TEXT)
        }
        // A pinned heading is a range: it opens today. Noon is in the day in every zone and season
        val opens = Intent()
        if (!section.pinned) {
            opens.putExtra(EXTRA_TIME, section.firstDay.atTime(12, 0).atZone(zone).toInstant().toEpochMilli())
        }
        views.setOnClickFillInIntent(R.id.row, opens)
        return views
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
        // Null when the event is not on
        val label = if (!item.onNow) {
            null
        } else {
            item.minutesLeft?.let {
                timeLeftText(it, context.getString(R.string.minutes_left), context.getString(R.string.hours_left))
            } ?: context.getString(R.string.now)
        }
        val opensCalendar = context.getString(R.string.opens_google_calendar)
        val description = rowDescription(title, time, label, event.location, event.calendarName, opensCalendar)
        // The calendar storage can hand out a colour without an alpha value
        val color = event.color or 0xFF000000.toInt()

        val views = layout(if (shadow) R.layout.widget_event else R.layout.widget_event_plain)
        val card = white(if (today) style.cardToday(look.background) else style.cardOther)
        views.setColorStateList(R.id.card, "setBackgroundTintList", ColorStateList.valueOf(card))
        views.show(R.id.glow, style.glow)
        if (style.glow) {
            views.setImageViewResource(R.id.glow, if (today) R.drawable.glow_today else R.drawable.glow_other)
            views.setInt(R.id.glow, "setColorFilter", color)
        }
        views.show(R.id.pill, style.pill != Pill.NONE)
        if (style.pill != Pill.NONE) {
            val pill = if (style.pill == Pill.GLOWING) R.drawable.pill_glow else R.drawable.pill_plain
            views.setImageViewResource(R.id.pill, pill)
            views.setInt(R.id.pill, "setColorFilter", color)
        }
        views.setTextViewText(R.id.time, if (label != null) withLabel(time, label) else time)
        views.setTextColor(R.id.time, detailColor(today))
        views.setTextViewText(R.id.title, title)
        views.setTextColor(R.id.title, TEXT)
        views.show(R.id.location, event.location != null)
        views.setTextViewText(R.id.location, event.location.orEmpty())
        views.setTextColor(R.id.location, detailColor(today))
        views.setInt(R.id.location, "setMaxLines", locationLines(context.resources.configuration.fontScale))
        views.setContentDescription(R.id.card, description)
        views.setOnClickFillInIntent(
            R.id.card,
            Intent()
                .putExtra(EXTRA_EVENT_ID, event.id)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end),
        )
        // The gap around the card is free space: it opens today
        views.setOnClickFillInIntent(R.id.row, Intent())
        return views
    }

    /**
     * Puts [label] after the time, as part of the same text: when they don't fit side by side, on a narrow
     * widget or with large text, the label moves below the time.
     */
    private fun withLabel(time: String, label: String): CharSequence {
        val text = SpannableStringBuilder(time).append("  ")
        val start = text.length
        // Non-breaking spaces keep the label in one piece, with its padding
        text.append('\u00A0').append(label.replace(' ', '\u00A0')).append('\u00A0')
        listOf(
            BackgroundColorSpan(style.nowFill),
            ForegroundColorSpan(NOW_TEXT),
            RelativeSizeSpan(0.9f),
        ).forEach { text.setSpan(it, start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return text
    }

    private fun image(text: String, sizeSp: Float, spacing: Float, color: Int, maxWidthDp: Int, halo: Int = 0): Bitmap {
        val maxWidth = (maxWidthDp * context.resources.displayMetrics.density).roundToInt()
        val image = textImage(context, text, sizeSp, spacing, color, maxWidth, shadow, halo)
        imageBytes += image.allocationByteCount
        return image
    }

    private fun date(day: LocalDate): String = day.format(dates)

    private fun layout(id: Int) = RemoteViews(context.packageName, id)

    private fun RemoteViews.show(id: Int, shown: Boolean) = setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private fun activity(opens: Class<*>): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, opens), PendingIntent.FLAG_IMMUTABLE)
}
