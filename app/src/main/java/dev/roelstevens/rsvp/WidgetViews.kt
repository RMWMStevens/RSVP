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
import android.util.SizeF
import android.util.TypedValue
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

/**
 * The widget as drawn, the size of the images drawn for it, how many events it lists and the size or sizes it
 * is drawn for.
 */
class WidgetDrawing(val views: RemoteViews, val imageBytes: Int, val events: Int, val sizes: List<WidgetSize>)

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
 * Returns the widget's layout at [background] percent, with or without a text shadow, and with or without the
 * [header].
 */
private fun widgetLayout(background: Int, header: Boolean): Int = if (hasShadow(background)) {
    if (header) R.layout.calendar_widget else R.layout.calendar_widget_low
} else {
    if (header) R.layout.calendar_widget_plain else R.layout.calendar_widget_low_plain
}

/**
 * Draws a widget of [size]: [content] in [look], under the date of [today] when it has a header, there with
 * the refresh button turning when [ring]. Its images go in [images]. It reads no settings or calendars, so the
 * debug build can draw made-up events.
 */
fun drawWidget(
    context: Context,
    content: WidgetContent,
    look: Look,
    today: LocalDate,
    size: WidgetSize,
    images: MutableMap<Any, Bitmap>,
    ring: Boolean,
): WidgetDrawing = WidgetPainter(context, look, size, images).widget(content, today, ring)

/** Draws a today widget of [size]: what is left of today, from the same [content] as the other widget. */
fun drawTodayWidget(
    context: Context,
    content: WidgetContent,
    look: Look,
    size: WidgetSize,
    images: MutableMap<Any, Bitmap>,
): WidgetDrawing = WidgetPainter(context, look, size, images).todayWidget(content)

/**
 * Returns one drawing that holds [draw] of each of [sizes], by the size in dp that the home screen gives.
 * Android picks from them by itself. [draw] puts its images in the map it gets, so that the drawings share
 * them.
 */
fun drawEach(sizes: Map<SizeF, WidgetSize>, draw: (WidgetSize, MutableMap<Any, Bitmap>) -> WidgetDrawing): WidgetDrawing {
    val images = HashMap<Any, Bitmap>()
    val drawings = sizes.mapValues { draw(it.value, images) }
    return WidgetDrawing(
        RemoteViews(drawings.mapValues { it.value.views }),
        images.values.sumOf { it.allocationByteCount },
        drawings.values.first().events,
        sizes.values.toList(),
    )
}

private class WidgetPainter(
    private val context: Context,
    private val look: Look,
    private val size: WidgetSize,
    private val images: MutableMap<Any, Bitmap>,
) {
    private val style = look.style
    private val shadow = hasShadow(look.background)
    private val locale = context.resources.configuration.locales[0]
    private val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    private val dates = DateTimeFormatter.ofPattern(pattern, locale)
    private val times = DateFormat.getTimeFormat(context)
    private var events = 0

    fun widget(content: WidgetContent, today: LocalDate, ring: Boolean): WidgetDrawing {
        val views = frame(size.header)
        if (size.header) header(views, today, ring)
        when (content) {
            is WidgetContent.Message -> message(views, content.text, content.opens)
            is WidgetContent.Events -> list(views, content.agenda, content.zone)
        }
        return drawn(views)
    }

    /** Draws the today widget, which has no header at any size. */
    fun todayWidget(content: WidgetContent): WidgetDrawing {
        val views = frame(header = false)
        val today = if (content is WidgetContent.Events) todayEvents(content.agenda) else emptyList()
        when {
            today.isNotEmpty() -> todayList(views, today)
            // Why the calendars can't be shown. "No events in the next 14 days" is about the other widget
            content is WidgetContent.Message && content.text != R.string.no_events ->
                message(views, content.text, content.opens)
            else -> message(views, R.string.no_events_today, OpenCalendarActivity::class.java)
        }
        return drawn(views)
    }

    private fun drawn(views: RemoteViews) =
        WidgetDrawing(views, images.values.sumOf { it.allocationByteCount }, events, listOf(size))

    /**
     * Sets the message's padding, small in a narrow widget: a long message at large text needs the room there.
     * The wide values are those of `widget_message.xml`.
     */
    private fun padMessage(views: RemoteViews) {
        val side = px(if (size.narrow) 8 else 18)
        views.setViewPadding(R.id.message, side, px(if (size.narrow) 4 else 14), side, 0)
    }

    /** Returns the widget's layout with its background, before the list or a message is in it. */
    private fun frame(header: Boolean): RemoteViews {
        val views = layout(widgetLayout(look.background, header))
        // A widget can be drawn over the one before it: every part is set, also the hidden ones
        views.show(R.id.background_image, look.background > 0)
        views.setInt(R.id.background_image, "setImageAlpha", alphaOf(look.background))
        // The free space
        views.setOnClickPendingIntent(R.id.widget, activity(OpenCalendarActivity::class.java))
        return views
    }

    private fun message(views: RemoteViews, text: Int, opens: Class<*>) {
        views.show(R.id.list, false)
        views.show(R.id.list_right, false)
        views.show(R.id.message, true)
        padMessage(views)
        views.setTextViewText(R.id.message, context.getText(text))
        views.setOnClickPendingIntent(R.id.message, activity(opens))
    }

    private fun header(views: RemoteViews, today: LocalDate, ring: Boolean) {
        views.show(R.id.date, !style.drawnText)
        views.show(R.id.date_image, style.drawnText)
        views.show(R.id.header_line, style.headerLine)
        views.setCharSequence(R.id.date, "setFormat12Hour", pattern)
        views.setCharSequence(R.id.date, "setFormat24Hour", pattern)
        views.setOnClickPendingIntent(R.id.date_tap, activity(OpenCalendarActivity::class.java))
        views.setOnClickPendingIntent(R.id.refresh, CalendarWidgetProvider.refreshIntent(context))
        views.setImageViewResource(R.id.refresh_icon, if (shadow) R.drawable.refresh_outlined else R.drawable.refresh)
        // A ring from a refresh that was cut short must not stay
        views.show(R.id.refresh_icon, !ring)
        views.show(R.id.refresh_ring, ring)
        if (!style.drawnText) return
        val text = date(today)
        // The refresh button takes 56 dp, the header's padding 8 after the image's margins, and the TalkBack
        // image after the date 1
        val image = image(text, 23f, 0.01f, TEXT, size.widthDp - 65, DATE_HALO)
        views.setImageViewBitmap(R.id.date_image, image)
        views.setContentDescription(R.id.date_image, text)
    }

    private fun list(views: RemoteViews, agenda: Agenda, zone: ZoneId) {
        val (left, right) = if (size.twoLists) twoLists(agenda.sections) else agenda.sections to emptyList()
        val width = if (right.isEmpty()) size.widthDp else size.widthDp / 2
        fill(views, R.id.list, sectionRows(left, agenda.today, zone, width))
        views.show(R.id.list_right, right.isNotEmpty())
        if (right.isNotEmpty()) fill(views, R.id.list_right, sectionRows(right, agenda.today, zone, width))
    }

    /** Returns the headings and events of [sections], for a list of [widthDp]. */
    private fun sectionRows(
        sections: List<AgendaSection>,
        today: LocalDate,
        zone: ZoneId,
        widthDp: Int,
    ): RemoteViews.RemoteCollectionItems.Builder {
        // Seven: the heading, event and narrow event layouts with a shadow and without, so a change of look or
        // width fits the list, and the space after the last row
        val items = items(viewTypes = 7)
        for (section in sections) {
            // Headings have negative IDs, so that they never match an event's
            val headingId = -(section.firstDay.toEpochDay() * 100_000 + section.lastDay.toEpochDay())
            items.addItem(headingId, heading(section, today, zone, widthDp))
            for (item in section.events) {
                events++
                val row = row(item, today = section.pinned || section.firstDay == today, showLocation = !size.low)
                items.addItem(rowId(item), row)
            }
        }
        return items
    }

    private fun todayList(views: RemoteViews, today: List<AgendaEvent>) {
        // Seven: the rows of one line, of two and narrow ones, each with a shadow and without, and the space
        // after the last
        val items = items(viewTypes = 7)
        val oneLine = !twoLines(size.widthDp, context.resources.configuration.fontScale)
        for (item in today) {
            events++
            items.addItem(rowId(item), row(item, today = true, oneLine = oneLine, showLocation = false))
        }
        views.show(R.id.list_right, false)
        fill(views, R.id.list, items)
    }

    private fun items(viewTypes: Int) =
        RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(viewTypes)

    private fun rowId(item: AgendaEvent): Long = (item.event.id shl 32) + item.event.begin / 60_000

    /** Puts [items] in the [list], with the space after the last row. */
    private fun fill(views: RemoteViews, list: Int, items: RemoteViews.RemoteCollectionItems.Builder) {
        views.show(list, true)
        views.show(R.id.message, false)
        // No heading or event gets this ID
        items.addItem(Long.MIN_VALUE, layout(R.layout.widget_end).apply { setOnClickFillInIntent(R.id.row, Intent()) })
        views.setRemoteAdapter(list, items.build())
        // Mutable, so that each row can fill in its event or day
        val openRow = PendingIntent.getActivity(
            context,
            0,
            Intent(context, OpenCalendarActivity::class.java).setAction(ACTION_OPEN_ROW),
            PendingIntent.FLAG_MUTABLE,
        )
        views.setPendingIntentTemplate(list, openRow)
    }

    private fun heading(section: AgendaSection, today: LocalDate, zone: ZoneId, widthDp: Int): RemoteViews {
        val text = when {
            section.pinned -> context.getString(R.string.range, date(section.firstDay), date(section.lastDay))
            section.firstDay == today -> context.getString(R.string.today)
            section.firstDay == today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> date(section.firstDay)
        }
        // Two dates take two lines in a narrow row: there only the last one shows. TalkBack reads both
        val shown = if (section.pinned && size.narrow) {
            context.getString(R.string.until_day, date(section.lastDay))
        } else {
            text
        }
        val views = layout(if (shadow) R.layout.widget_heading else R.layout.widget_heading_plain)
        views.show(R.id.heading_text, !style.drawnText)
        views.show(R.id.heading_image, style.drawnText)
        views.show(R.id.heading_line, style.headingLine != 0)
        views.setInt(R.id.heading_line, "setBackgroundColor", style.headingLine)
        // In a low widget the layout's minimum height would push the next event out. A widget under 200 dp
        // wide has the same layout when it is low and when it is not, so there a row can be drawn over the other
        // one: the height is also set back
        if (size.low) {
            views.setInt(R.id.row, "setMinimumHeight", 0)
        } else if (!size.header) {
            views.setInt(R.id.row, "setMinimumHeight", px(44))
        }
        if (style.drawnText) {
            // 18 dp from both edges of the list
            val image = image(shown.uppercase(locale), 12f, 0.12f, HEADING_TEXT, widthDp - 36)
            views.setImageViewBitmap(R.id.heading_image, image)
        } else {
            views.setTextViewText(R.id.heading_text, shown)
            views.setTextColor(R.id.heading_text, HEADING_TEXT)
        }
        // A pinned heading is a range: it opens today. Noon is in the day in every zone and season
        val opens = Intent()
        if (!section.pinned) {
            opens.putExtra(EXTRA_TIME, section.firstDay.atTime(12, 0).atZone(zone).toInstant().toEpochMilli())
        }
        // Starts with what shows, so that voice control finds the row by it
        val read = if (shown == text) text else "$shown, $text"
        views.setContentDescription(R.id.row, "$read, ${context.getString(R.string.opens_google_calendar)}")
        views.setOnClickFillInIntent(R.id.row, opens)
        return views
    }

    /**
     * Returns an event's row. With [oneLine] it is the today widget's short row, which has the same view IDs
     * but no location view: Android skips what is set on it.
     */
    private fun row(
        item: AgendaEvent,
        today: Boolean,
        oneLine: Boolean = false,
        showLocation: Boolean = true,
    ): RemoteViews {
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

        val narrow = size.narrow
        val views = layout(
            when {
                oneLine -> if (shadow) R.layout.widget_event_short else R.layout.widget_event_short_plain
                narrow -> if (shadow) R.layout.widget_event_narrow else R.layout.widget_event_narrow_plain
                else -> if (shadow) R.layout.widget_event else R.layout.widget_event_plain
            },
        )
        if (narrow) padNarrow(views)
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
        val allDay = context.getString(R.string.all_day)
        val shown = rowTime(item, time, times.format(Date(event.begin)), allDay, label, narrow, oneLine)
        val shownTime: CharSequence = when {
            shown.label == null -> shown.time.orEmpty()
            shown.time == null -> filledLabel(shown.label)
            else -> withLabel(shown.time, shown.label)
        }
        views.setTextViewText(R.id.time, shownTime)
        views.setTextColor(R.id.time, detailColor(today))
        views.setTextViewText(R.id.title, title)
        views.setTextColor(R.id.title, TEXT)
        views.show(R.id.location, showLocation && event.location != null)
        views.setTextViewText(R.id.location, event.location.orEmpty())
        views.setTextColor(R.id.location, detailColor(today))
        views.setInt(R.id.location, "setMaxLines", locationLines(context.resources.configuration.fontScale, narrow))
        // A card of one line is under 48 dp tall, so there the whole row takes the event's tap
        val tapped = if (oneLine) R.id.row else R.id.card
        views.setContentDescription(tapped, description)
        views.setOnClickFillInIntent(
            tapped,
            Intent()
                .putExtra(EXTRA_EVENT_ID, event.id)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end),
        )
        // The gap around a card is free space: it opens today
        if (!oneLine) views.setOnClickFillInIntent(R.id.row, Intent())
        return views
    }

    /**
     * Gives the text of a narrow row 14 dp more room than `widget_event_body.xml` does: 8 at the start and 6
     * at the end. Without a pill the text keeps 10 dp from the card's edge, and gets 8 dp more.
     */
    private fun padNarrow(views: RemoteViews) {
        val start = px(if (style.pill == Pill.NONE) 8 else 2)
        views.setViewPadding(R.id.card, start, px(8), px(8), px(8))
        views.setViewLayoutMargin(R.id.texts, RemoteViews.MARGIN_START, 2f, TypedValue.COMPLEX_UNIT_DIP)
    }

    /**
     * Puts [label] after the time, as part of the same text: when they don't fit side by side, on a narrow
     * widget or with large text, the label moves below the time.
     */
    private fun withLabel(time: String, label: String): CharSequence =
        SpannableStringBuilder(time).append("  ").append(filledLabel(label))

    /** Returns [label] in dark text on the style's colour. */
    private fun filledLabel(label: String): CharSequence {
        // Non-breaking spaces keep the label in one piece, with its padding
        val text = SpannableStringBuilder().append('\u00A0').append(label.replace(' ', '\u00A0')).append('\u00A0')
        listOf(
            BackgroundColorSpan(style.nowFill),
            ForegroundColorSpan(NOW_TEXT),
            RelativeSizeSpan(0.9f),
        ).forEach { text.setSpan(it, 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return text
    }

    private fun image(text: String, sizeSp: Float, spacing: Float, color: Int, maxWidthDp: Int, halo: Int = 0): Bitmap {
        val maxWidth = (maxWidthDp * context.resources.displayMetrics.density).roundToInt()
        return textImage(context, images, text, sizeSp, spacing, color, maxWidth, shadow, halo)
    }

    private fun px(dp: Int): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private fun date(day: LocalDate): String = day.format(dates)

    private fun layout(id: Int) = RemoteViews(context.packageName, id)

    private fun RemoteViews.show(id: Int, shown: Boolean) = setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private fun activity(opens: Class<*>): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, opens), PendingIntent.FLAG_IMMUTABLE)
}
