package dev.roelstevens.rsvp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Parcel
import android.provider.CalendarContract
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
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
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val ACTION_OPEN_ROW = "dev.roelstevens.rsvp.OPEN_ROW"

/** The date in the header, and the space between its letters. */
private const val DATE_SP = 23f
const val DATE_SPACING = 0.01f

/** The label button's text. */
private const val LABEL_SIZE = 13f

/** A message's text as an image: the largest size of `widget_message.xml`. */
private const val MESSAGE_SP = 16f

/** An event's texts in sp at 100%, as the row layouts have them. */
const val TITLE_SP = 16f
const val DETAIL_SP = 13f
const val NOW_LABEL_SP = 12f

/** A one-line row's time is this wide or more at 100%, so that titles line up. */
const val TIME_WIDTH_SP = 46f

/** The room in dp that `widget_event_body.xml` has around a card's content, and `widget_event_short_body.xml`. */
private const val CARD_GAP = 5f
private const val CARD_START = 6f
private const val CARD_END = 14f
private const val CARD_ENDS = 8f
private const val CARD_HEIGHT = 56
private const val SHORT_END = 12f
private const val SHORT_ENDS = 4f
private const val SHORT_HEIGHT = 38

/** The pill's minimum height with the time on the left; with the time on the right it holds nothing up. */
private const val PILL_MIN_HEIGHT = 42f

/** A row's event. A row without one opens a day. */
const val EXTRA_EVENT_ID = "eventId"

/** The time of the day that a row without an event opens. Without it: today. */
const val EXTRA_TIME = "time"

/**
 * The widget as drawn, the size of the images drawn for it, how many events it lists and the size or sizes it
 * is drawn for.
 */
class WidgetDrawing(val views: RemoteViews, val imageBytes: Int, val events: Int, val sizes: List<WidgetSize>)

/** Returns [dp] in pixels. */
internal fun Context.px(dp: Float): Int = (dp * resources.displayMetrics.density).roundToInt()

/** Returns [value] dp in pixels. */
internal fun Context.dp(value: Int): Int = px(value.toFloat())

/** Returns the width in dp of [text] at [textSize] in [unit]. */
internal fun Context.textWidthDp(
    text: String,
    textSize: Float,
    spacing: Float,
    typeface: Typeface,
    unit: Int = TypedValue.COMPLEX_UNIT_SP,
): Int {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        this.textSize = TypedValue.applyDimension(unit, textSize, resources.displayMetrics)
        letterSpacing = spacing
    }
    return ceil(Layout.getDesiredWidth(text, paint) / resources.displayMetrics.density).toInt()
}

internal fun RemoteViews.show(id: Int, shown: Boolean) = setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

/** Returns the widget's layout for [look], with or without the [header]. */
private fun widgetLayout(look: Look, header: Boolean): Int = when {
    look.style.plates != null -> if (header) R.layout.calendar_widget_plated else R.layout.calendar_widget_low_plated
    hasShadow(look.background) -> if (header) R.layout.calendar_widget else R.layout.calendar_widget_low
    else -> if (header) R.layout.calendar_widget_plain else R.layout.calendar_widget_low_plain
}

/**
 * Draws [widget] at [size]: [content], under the date of [today] when it has a header, there with the label
 * button and, when `SHOW_REFRESH`, the refresh button, turning when [ring]. Its images go in [images]. It
 * reads no settings or calendars, so the debug build can draw made-up events.
 */
fun drawWidget(
    context: Context,
    content: WidgetContent,
    widget: DrawnWidget,
    today: LocalDate,
    size: WidgetSize,
    images: LinkedHashMap<Any, Bitmap>,
    ring: Boolean,
): WidgetDrawing = WidgetPainter(context, widget, size, images).widget(content, today, ring)

/** Draws a today widget of [size]: what is left of today, from the same [content] as the other widget. */
fun drawTodayWidget(
    context: Context,
    content: WidgetContent,
    widget: DrawnWidget,
    size: WidgetSize,
    images: LinkedHashMap<Any, Bitmap>,
): WidgetDrawing = WidgetPainter(context, widget, size, images).todayWidget(content)

/**
 * Returns one drawing that holds [draw] of each of [sizes], in their order, by the size in dp that the home
 * screen gives. Android picks from them by itself. [keptSizes] decides which sizes stay in the update:
 * each is kept while the update stays within [MAX_UPDATE_BYTES], measured on the parcel the update writes;
 * a size that would pass the limit is dropped, and the next is tried against the sizes kept so far. The
 * first size always stays. [draw] puts its images in the map it gets, so that the drawings share them. Sizes
 * drawn at the same [WidgetSize] are drawn once and get a copy each: Android writes the size on the views.
 */
fun drawEach(sizes: Map<SizeF, WidgetSize>, draw: (WidgetSize, LinkedHashMap<Any, Bitmap>) -> WidgetDrawing): WidgetDrawing {
    val images = LinkedHashMap<Any, Bitmap>()
    val drawn = HashMap<SizeF, WidgetDrawing>()
    // Only drawings that stay: a dropped one's images leave the map again
    val made = HashMap<WidgetSize, WidgetDrawing>()
    val entries = sizes.entries.toList()
    // The bytes of a set of sizes do not change once its sizes are drawn, so each set is measured once
    val measured = HashMap<List<Int>, Int>()
    fun measure(candidate: List<Int>): Int = measured.getOrPut(candidate) {
        updateBytes(candidate.associate { index -> entries[index].key to drawn.getValue(entries[index].key) })
    }
    var kept = emptyList<Int>()
    for ((index, entry) in entries.withIndex()) {
        val before = LinkedHashMap(images)
        drawn[entry.key] = made[entry.value]?.let { WidgetDrawing(RemoteViews(it.views), it.imageBytes, it.events, it.sizes) }
            ?: draw(entry.value, images)
        // keptSizes tries the sizes in order and measures the same drawings at every step, so its verdict
        // for an earlier size is the same each time. Only the new size's verdict is used here, to roll
        // back a dropped size's images before the next size is drawn
        kept = keptSizes(index + 1, ::measure)
        if (index in kept) {
            made[entry.value] = drawn.getValue(entry.key)
        } else {
            // This size would push the update over the limit: drop the images only it added
            images.clear()
            images.putAll(before)
        }
    }
    val staying = kept.map { entries[it] }
    return WidgetDrawing(
        RemoteViews(staying.associate { it.key to drawn.getValue(it.key).views }),
        images.values.sumOf { it.allocationByteCount },
        drawn.getValue(staying.first().key).events,
        staying.map { it.value },
    )
}

/** Returns the bytes this update writes to a parcel. */
internal fun RemoteViews.parcelBytes(): Int {
    val parcel = Parcel.obtain()
    writeToParcel(parcel, 0)
    return parcel.dataSize().also { parcel.recycle() }
}

/** Returns the bytes the update of [drawings] writes to a parcel. */
private fun updateBytes(drawings: Map<SizeF, WidgetDrawing>): Int =
    RemoteViews(drawings.mapValues { it.value.views }).parcelBytes()

private class WidgetPainter(
    private val context: Context,
    private val widget: DrawnWidget,
    private val size: WidgetSize,
    /** In the order they are added: the last ones are dropped when they pass their limit. */
    private val images: LinkedHashMap<Any, Bitmap>,
) {
    private val settings = widget.settings
    private val look = settings.look
    private val filter = widget.filter
    private val style = look.style

    /** How large an event's texts are, with the phone's text size. */
    private val textScale = look.textScale(context.resources.configuration.fontScale)

    /** Draws what differs in a style with plates, which has no text shadow. */
    private val plated = style.plates?.let { PlatedViews(context, it, size, images, look) }
    private val shadow = plated == null && hasShadow(look.background)
    private val locale = context.resources.configuration.locales[0]
    private val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    private val dates = DateTimeFormatter.ofPattern(pattern, locale)
    private val shortPattern = DateFormat.getBestDateTimePattern(locale, "dMMM")
    private val times = DateFormat.getTimeFormat(context)
    private var events = 0

    /** What the images of a style with its own font may take; the screen's size sets Android's limit. */
    private val budget = context.resources.displayMetrics.let { ImageBudget(imageCap(it.widthPixels, it.heightPixels)) }

    fun widget(content: WidgetContent, today: LocalDate, ring: Boolean): WidgetDrawing {
        val views = frame(size.header)
        if (size.header) header(views, today, ring)
        when (content) {
            is WidgetContent.Message -> message(views, content)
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
            // Why the calendars can't be shown. "No events in the next days" is about the other widget
            content is WidgetContent.Message && content.reason != Reason.NO_EVENTS -> message(views, content)
            // This widget has no other place for the filter, so the message names it
            else -> message(views, noEventsToday(), activity(OpenCalendarActivity::class.java))
        }
        return drawn(views)
    }

    private fun noEventsToday(): CharSequence =
        filter.shown?.let { context.getString(R.string.no_events_today_for, it) }
            ?: context.getText(R.string.no_events_today)

    private fun drawn(views: RemoteViews) =
        WidgetDrawing(views, images.values.sumOf { it.allocationByteCount }, events, listOf(size))

    /** The room in dp at each side of a message. */
    private fun messageSide(): Int = if (size.narrow) 8 else 18

    /**
     * Sets a message's padding, small in a narrow widget: a long message at large text needs the room there.
     * [less] dp comes off the start, top and end. The wide values are those of `widget_message.xml`.
     */
    private fun padMessage(views: RemoteViews, id: Int, less: Int = 0) {
        val side = px(messageSide() - less)
        views.setViewPadding(id, side, px((if (size.narrow) 4 else 14) - less), side, 0)
    }

    /** Returns the widget's layout with its background, before the list or a message is in it. */
    private fun frame(header: Boolean): RemoteViews {
        val views = layout(widgetLayout(look, header))
        // A widget can be drawn over the one before it: every part is set, also the hidden ones, so an
        // earlier tint must not stay. setInt, not setColor: the colour is a value here, not a resource ID
        // as the plated styles have
        views.show(R.id.background_image, look.background > 0)
        views.setInt(R.id.background_image, "setImageAlpha", alphaOf(look.background))
        if (plated != null) plated.background(views)
        else views.setInt(R.id.background_image, "setColorFilter", style.backgroundColor)
        // The free space
        views.setOnClickPendingIntent(R.id.widget, activity(OpenCalendarActivity::class.java))
        return views
    }

    /** Puts why there are no events in the list's place, with what a tap on it opens. */
    private fun message(views: RemoteViews, message: WidgetContent.Message) {
        val resources = context.resources
        val days = message.days
        val text: CharSequence = when (message.reason) {
            Reason.NEEDS_ACCESS -> context.getText(R.string.needs_access)
            Reason.PICK_CALENDARS -> context.getText(R.string.pick_calendars_tap)
            Reason.CANNOT_READ -> context.getText(R.string.cannot_read)
            Reason.NO_EVENTS -> message.label?.let {
                resources.getQuantityString(R.plurals.no_events_for, days, it, days)
            } ?: resources.getQuantityString(R.plurals.no_events, days, days)
        }
        val opens = when (message.reason) {
            Reason.PICK_CALENDARS -> editScreen()
            Reason.NO_EVENTS -> activity(OpenCalendarActivity::class.java)
            Reason.NEEDS_ACCESS, Reason.CANNOT_READ -> activity(MainActivity::class.java)
        }
        message(views, text, opens)
    }

    private fun message(views: RemoteViews, text: CharSequence, opens: PendingIntent) {
        views.show(R.id.list, false)
        views.show(R.id.list_right, false)
        // Set in every style: a widget can be drawn over one of another style
        views.show(R.id.message, !style.ownFont)
        views.show(R.id.message_drawn, style.ownFont)
        if (style.ownFont) {
            drawnMessage(views, text)
        } else if (plated == null) {
            padMessage(views, R.id.message)
            views.setTextViewText(R.id.message, text)
        } else {
            plated.message(views, text)
        }
        views.setOnClickPendingIntent(if (style.ownFont) R.id.message_drawn else R.id.message, opens)
    }

    /** Puts the message in as an image, with the text view's padding less the room that the image has. */
    private fun drawnMessage(views: RemoteViews, text: CharSequence) {
        padMessage(views, R.id.message_drawn, less = 3)
        val width = px(size.widthDp - 2 * messageSide())
        views.setImageViewBitmap(R.id.message_image, textImage(context, images, text, MESSAGE_SP, 0f, TEXT, width, shadow))
        views.setContentDescription(R.id.message_drawn, text)
    }

    private fun header(views: RemoteViews, today: LocalDate, ring: Boolean) {
        views.show(R.id.header_line, style.headerLine)
        if (style.headerLine) views.setImageViewResource(R.id.header_line, style.headerLineImage)
        views.setOnClickPendingIntent(R.id.date_tap, activity(OpenCalendarActivity::class.java))
        plated?.header(views)
        // Set in both cases: a widget can be drawn over the one before it
        views.show(R.id.refresh, SHOW_REFRESH)
        if (SHOW_REFRESH) {
            views.setOnClickPendingIntent(R.id.refresh, CalendarWidgetProvider.refreshIntent(context))
            if (plated == null) {
                val icon = if (shadow) R.drawable.refresh_outlined else R.drawable.refresh
                views.setImageViewResource(R.id.refresh_icon, icon)
            } else {
                plated.refreshButton(views)
            }
            // A ring from a refresh that was cut short must not stay
            views.show(R.id.refresh_icon, !ring)
            views.show(R.id.refresh_ring, ring)
        } else {
            // The label button takes the refresh button's place at the end of the bar
            views.setViewLayoutMargin(
                R.id.label, RemoteViews.MARGIN_END, plated?.endMarginDp ?: 8f, TypedValue.COMPLEX_UNIT_DIP,
            )
        }
        val room = roomForDate(labelButton(views))
        // A date that does not fit at all is left out, so that the label button stays
        val dated = room >= MIN_DATE_ROOM_DP
        when {
            !dated -> {
                listOf(R.id.date, R.id.date_image, R.id.date_text).forEach { views.show(it, false) }
                plated?.noDate(views)
            }
            plated != null -> platedDate(views, today, room, plated)
            else -> {
                views.show(R.id.date, !style.drawnText)
                views.show(R.id.date_image, style.drawnText)
                if (style.drawnText) drawnDate(views, today, room) else clockDate(views, today, room)
            }
        }
        // TalkBack reads the whole date here, whatever shows. On the date itself TextClock would overwrite it
        views.setContentDescription(R.id.date_tap, "${date(today)}, ${context.getString(R.string.opens_calendar)}")
    }

    /**
     * Sets the button that shows the filter, and returns its width in dp: 0 without a label to step to and
     * none on, when there is no button. The button steps through the labels of ticked calendars only, but
     * shows a picked label of another kind.
     */
    private fun labelButton(views: RemoteViews): Int {
        val there = filter.stepped.isNotEmpty() || filter.shown != null
        views.show(R.id.label, there)
        if (!there) return 0
        val all = filter.names.all ?: context.getString(R.string.all)
        val shown = filter.shown ?: all
        val next = filter.next ?: all
        views.show(R.id.label_text, !style.ownFont)
        views.show(R.id.label_image, style.ownFont)
        views.setTextViewText(R.id.label_text, shown)
        plated?.labelButton(views)
        views.setContentDescription(R.id.label, context.getString(R.string.label_button, shown, next))
        views.setOnClickPendingIntent(R.id.label, CalendarWidgetProvider.labelIntent(context, widget.id, filter.next))
        // As `widget_body.xml` draws it: 9 dp at each side of the text in a pill of 36 dp or more, 2 dp of the
        // button at each side of the pill, and 48 dp or more in all
        val typeface = if (style.ownFont) chakraFont(context) else Typeface.DEFAULT
        fun width(unit: Int) = maxOf(48, maxOf(36, context.textWidthDp(shown, LABEL_SIZE, 0f, typeface, unit) + 18) + 4)
        // At large text a long label can leave the date no room: then the label keeps its size at normal text
        val grows = roomForDate(width(TypedValue.COMPLEX_UNIT_SP)) >= MIN_DATE_ROOM_DP
        val unit = if (grows) TypedValue.COMPLEX_UNIT_SP else TypedValue.COMPLEX_UNIT_DIP
        views.setTextViewTextSize(R.id.label_text, unit, LABEL_SIZE)
        if (style.ownFont) {
            val image = textImage(context, images, shown, LABEL_SIZE, 0f, TEXT_SOFT, px(size.widthDp), shadow, unit = unit)
            views.setImageViewBitmap(R.id.label_image, image)
        }
        return width(unit)
    }

    private fun roomForDate(labelDp: Int): Int =
        plated?.let { dateRoom(size.widthDp, labelDp, it.besideDateDp) } ?: dateRoom(size.widthDp, labelDp)

    /**
     * Returns the date for [room] dp: with its weekday when that fits, else without, and then the size it
     * takes to fit. [written] is how the style writes it and [width] how wide that is in dp.
     */
    private fun fittingDate(
        today: LocalDate,
        room: Int,
        sizeSp: Float = DATE_SP * look.dateText / 100,
        written: (String) -> String = { it },
        width: (String, Float) -> Int,
    ): Triple<Boolean, String, Float> {
        val full = written(date(today))
        if (width(full, sizeSp) <= room) return Triple(true, full, sizeSp)
        val short = written(today.format(DateTimeFormatter.ofPattern(shortPattern, locale)))
        // From Android 14 on, large text does not grow in proportion to its size in sp, so each size is measured
        var size = sizeSp
        while (size > 1 && width(short, size) > room) size--
        return Triple(false, short, size)
    }

    private fun platedDate(views: RemoteViews, today: LocalDate, room: Int, plated: PlatedViews) {
        val (_, text, size) = fittingDate(today, room, plated.dateSp, plated::written, plated::dateWidth)
        plated.date(views, text, size, room)
    }

    private fun drawnDate(views: RemoteViews, today: LocalDate, room: Int) {
        val chakra = chakraFont(context)
        val (_, text, size) = fittingDate(today, room) { text, sp -> context.textWidthDp(text, sp, DATE_SPACING, chakra) }
        val halo = style.dateHalo(look.background)
        val date = textImage(context, images, text, size, DATE_SPACING, TEXT, px(room), shadow, halo)
        views.setImageViewBitmap(R.id.date_image, date)
    }

    private fun clockDate(views: RemoteViews, today: LocalDate, room: Int) {
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val (weekday, _, size) = fittingDate(today, room) { text, sp -> context.textWidthDp(text, sp, DATE_SPACING, medium) }
        val shown = if (weekday) pattern else shortPattern
        views.setCharSequence(R.id.date, "setFormat12Hour", shown)
        views.setCharSequence(R.id.date, "setFormat24Hour", shown)
        views.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_SP, size)
    }

    private fun list(views: RemoteViews, agenda: Agenda, zone: ZoneId) {
        val (left, right) = if (size.twoLists) twoLists(agenda.sections) else agenda.sections to emptyList()
        val width = if (right.isEmpty()) size.widthDp else size.widthDp / 2
        fill(views, R.id.list, sectionRows(left, agenda.today, zone, width, first = true))
        views.show(R.id.list_right, right.isNotEmpty())
        if (right.isNotEmpty()) {
            fill(views, R.id.list_right, sectionRows(right, agenda.today, zone, width, first = false))
        }
    }

    /** Returns the headings and events of [sections], for a list of [widthDp]. */
    private fun sectionRows(
        sections: List<AgendaSection>,
        today: LocalDate,
        zone: ZoneId,
        widthDp: Int,
        first: Boolean,
    ): RemoteViews.RemoteCollectionItems.Builder {
        // Seven: more than the row layouts one list can get (heading, event and narrow event, both also as `_drawn`,
        // and the space after the last row), also after a change of width. Another look has a widget layout, and so
        // a list, of its own
        val items = items(viewTypes = 7)
        for ((index, section) in sections.withIndex()) {
            // Headings have negative IDs, so that they never match an event's
            val headingId = -(section.firstDay.toEpochDay() * 100_000 + section.lastDay.toEpochDay())
            // Without a header the first heading names the filter, so that it is not a surprise, and an own name
            // for "all" when there are labels to filter on
            val label = (filter.shown ?: filter.names.all?.takeIf { filter.stepped.isNotEmpty() })
                .takeIf { index == 0 && !size.header && first }
            items.addItem(headingId, heading(section, today, zone, widthDp, label))
            for ((place, item) in section.events.withIndex()) {
                events++
                val row = row(
                    item,
                    today = !item.ended && (section.pinned || section.firstDay == today),
                    showLocation = settings.location && !size.low,
                    first = place == 0,
                    last = place == section.events.lastIndex,
                    widthDp = widthDp,
                )
                items.addItem(rowId(item), row)
            }
        }
        return items
    }

    private fun todayList(views: RemoteViews, today: List<AgendaEvent>) {
        // Eight: more than the rows of one line, of two and narrow ones, each also as `_drawn`, and the space after
        // the last, as above
        val items = items(viewTypes = 8)
        val oneLine = !twoLines(size.widthDp, textScale)
        for ((place, item) in today.withIndex()) {
            events++
            val row = row(
                item,
                today = !item.ended,
                oneLine = oneLine,
                showLocation = false,
                first = place == 0,
                last = place == today.lastIndex,
                widthDp = size.widthDp,
            )
            items.addItem(rowId(item), row)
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
        views.show(R.id.message_drawn, false)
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

    private fun heading(
        section: AgendaSection,
        today: LocalDate,
        zone: ZoneId,
        widthDp: Int,
        label: String?,
    ): RemoteViews {
        val text = when {
            section.pinned -> context.getString(R.string.range, date(section.firstDay), date(section.lastDay))
            section.firstDay == today -> context.getString(R.string.today)
            section.firstDay == today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> date(section.firstDay)
        }
        // Two dates take two lines in a narrow row: there only the last one shows. TalkBack reads both
        val day = if (section.pinned && size.narrow) {
            context.getString(R.string.until_day, date(section.lastDay))
        } else {
            text
        }
        val shown = label?.let { context.getString(R.string.filtered_heading, day, it) } ?: day
        val views = plated?.heading(shown, widthDp) ?: plainHeading(shown, widthDp)
        // The room above the heading follows its slider, in both heading layouts and every widget size
        views.setViewPadding(R.id.row, px(10), context.px(daySpaceDp(look.daySpace)), px(10), px(3))
        // A pinned heading is a range: it opens today. Noon is in the day in every zone and season
        val opens = Intent()
        if (!section.pinned) {
            opens.putExtra(EXTRA_TIME, section.firstDay.atTime(12, 0).atZone(zone).toInstant().toEpochMilli())
        }
        // Starts with what shows, so that voice control finds the row by it
        val read = if (day == text) shown else "$shown, $text"
        views.setContentDescription(R.id.row, "$read, ${context.getString(R.string.opens_calendar)}")
        views.setOnClickFillInIntent(R.id.row, opens)
        return views
    }

    /** Returns a heading of a style without plates. */
    private fun plainHeading(shown: String, widthDp: Int): RemoteViews {
        val views = layout(if (shadow) R.layout.widget_heading else R.layout.widget_heading_plain)
        // 18 dp from both edges of the list. In a style with its own font, a heading over the images' limit
        // takes the phone's font like the rows after it
        val image = if (style.drawnText) {
            val draw = {
                textImage(context, images, shown.uppercase(locale), 12f, 0.12f, HEADING_TEXT, px(widthDp - 36), shadow)
            }
            if (style.ownFont) capped(draw) else draw()
        } else {
            null
        }
        views.show(R.id.heading_text, image == null)
        views.show(R.id.heading_image, image != null)
        views.show(R.id.heading_line, style.headingLine != 0)
        views.setInt(R.id.heading_line, "setBackgroundColor", style.headingLine)
        if (image != null) {
            views.setImageViewBitmap(R.id.heading_image, image)
        } else {
            views.setTextViewText(R.id.heading_text, shown)
            views.setTextColor(R.id.heading_text, HEADING_TEXT)
        }
        return views
    }

    /**
     * Returns an event's row. With [oneLine] it is the today widget's short row, which has the same view IDs
     * but no location view: Android skips what is set on it. [widthDp] is the width of the row's list.
     */
    private fun row(
        item: AgendaEvent,
        today: Boolean,
        oneLine: Boolean = false,
        showLocation: Boolean,
        first: Boolean,
        last: Boolean,
        widthDp: Int,
    ): RemoteViews {
        val event = item.event
        val title = event.title.ifBlank { context.getString(R.string.no_title) }
        val until = item.until?.let { context.getString(R.string.until, date(it)) }.orEmpty()
        val start = times.format(Date(event.begin))
        val end = times.format(Date(event.end))
        val allDay = context.getString(R.string.all_day)
        val time = (if (event.allDay) allDay else context.getString(R.string.range, start, end)) + until
        // Null when the event is not on and did not end today
        val label = when {
            item.ended -> context.getString(R.string.ended)
            !item.onNow -> null
            else -> item.minutesLeft?.let {
                timeLeftText(it, context.getString(R.string.minutes_left), context.getString(R.string.hours_left))
            } ?: context.getString(R.string.now)
        }
        val opensCalendar = context.getString(R.string.opens_calendar)
        val description = rowDescription(title, time, label, event.location, event.calendarName, opensCalendar)
        // The calendar storage can hand out a colour without an alpha value
        val color = event.color or 0xFF000000.toInt()

        val narrow = size.narrow
        // One "Until" for the last day and the end time
        val endOnly = context.getString(R.string.until_day, item.until?.let { "${date(it)}, $end" } ?: end)
        val right = settings.time.right
        // In a one-line row the length stays out where the time has no room for it, so that the time keeps
        // to one line
        val length = if (showsLength(oneLine, widthDp, textScale, settings.time)) eventLength(
            event,
            context.getString(R.string.length_under_an_hour),
            context.getString(R.string.length_hours),
            context.getString(R.string.length_hours_minutes),
            context.getString(R.string.length_days),
            context.getString(R.string.length_days_hours),
        ) else null
        val shown = if (right) {
            rowTimeRight(item, start, allDay, label, length, settings.time)
        } else {
            rowTime(item, time, start, allDay, label, narrow, oneLine, settings.time, endOnly)
        }
        // With the time on the right it stands at the end of the title's first line, or above the title
        // without room. The today widget keeps one line per event, so there it always stands at the end
        val timeAtRight = right && (oneLine || timeOnRight(widthDp, textScale, settings.time.length))
        val location = event.location.takeIf { showLocation }
        val views = plated?.let {
            val lastDay = item.until?.let { day -> context.getString(R.string.until_day, date(day)) }
            // With the time on the right the column holds no time: Ticket keeps a plain band
            val column = if (right) emptyList() else timeColumn(event, settings.time, allDay, start, end, endOnly, lastDay)
            val row = it.row(
                PlatedEvent(title, shown, column, location, color, today, first, last),
                oneLine,
                right,
                timeAtRight,
                timeBeside(size.widthDp, textScale),
                widthDp,
            )
            row.setInt(R.id.location, "setMaxLines", locationLines(textScale, narrow))
            row
        } ?: plainRow(title, shown, location, color, today, item.onNow, oneLine, timeAtRight, widthDp)
        // A maximum width, so that a long time ("All day, until …") wraps and leaves the title its room
        if (oneLine) {
            views.setInt(R.id.time, "setMaxWidth", px(size.widthDp * 2 / 5))
            views.setInt(R.id.time_right, "setMaxWidth", px(size.widthDp * 2 / 5))
        }

        fun eventIntent() = Intent()
            .putExtra(EXTRA_EVENT_ID, event.id)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)

        // A card of one line is under 48 dp tall, so there the whole row takes the event's tap
        val tapped = if (oneLine) R.id.row else R.id.card
        views.setContentDescription(tapped, description)
        views.setOnClickFillInIntent(tapped, eventIntent())
        // The gap around a card opens today, or the event too with the time on the right, whose card can be
        // under 44 dp: the whole row is the target then. The row also keeps the 44 dp target itself, rounded
        // up to whole pixels: Android cuts margins down to whole pixels, so the card's minimum alone can
        // leave the row just under 44 dp
        if (right && !oneLine) {
            views.setInt(R.id.row, "setMinimumHeight", ceil(ROW_DP * context.resources.displayMetrics.density).toInt())
        } else {
            views.setInt(R.id.row, "setMinimumHeight", 0)
        }
        if (!oneLine) views.setOnClickFillInIntent(R.id.row, if (right) eventIntent() else Intent())
        return views
    }

    /** Returns the row of a style without plates, with its texts. */
    private fun plainRow(
        title: String,
        shown: RowTime,
        location: String?,
        color: Int,
        today: Boolean,
        onNow: Boolean,
        oneLine: Boolean,
        timeAtRight: Boolean,
        widthDp: Int,
    ): RemoteViews {
        val narrow = size.narrow
        val shownTime: CharSequence = when {
            shown.label == null -> shown.time.orEmpty()
            shown.time == null -> filledLabel(shown.label)
            else -> withLabel(shown.time, shown.label)
        }
        // Null in a style with the phone's fonts, and for a row whose images no longer fit the update
        val pictures = if (style.ownFont) {
            capped { rowImages(title, shownTime, location, detailColor(today), oneLine, timeAtRight, widthDp) }
        } else {
            null
        }
        val views = layout(
            when {
                pictures != null -> when {
                    oneLine -> R.layout.widget_event_short_drawn
                    narrow -> R.layout.widget_event_narrow_drawn
                    else -> R.layout.widget_event_drawn
                }
                oneLine -> if (shadow) R.layout.widget_event_short else R.layout.widget_event_short_plain
                narrow -> if (shadow) R.layout.widget_event_narrow else R.layout.widget_event_narrow_plain
                else -> if (shadow) R.layout.widget_event else R.layout.widget_event_plain
            },
        )
        sizeCard(views, oneLine)
        val card = white(if (today) style.cardToday(look.background) else style.cardOther)
        views.setColorStateList(R.id.card_fill, "setBackgroundTintList", ColorStateList.valueOf(card))
        views.show(R.id.glow, style.glow)
        views.show(R.id.today_line, style.glow && today)
        if (style.glow) {
            views.setImageViewResource(R.id.glow, if (today) R.drawable.glow_today else R.drawable.glow_other)
            views.setInt(R.id.glow, "setColorFilter", color)
            if (today) {
                views.setImageViewResource(R.id.today_line, if (onNow) R.drawable.line_now else R.drawable.line_today)
                views.setInt(R.id.today_line, "setColorFilter", color)
            }
        }
        // The bar of `line_now` takes the pill's place and keeps its room, so the texts stay where they
        // are. Classic has no bar image, so its pill stays visible. Set in every case: rows are reused
        views.setViewVisibility(R.id.pill, if (onNow && style.glow) View.INVISIBLE else View.VISIBLE)
        val pill = if (style.pill == Pill.GLOWING) R.drawable.pill_glow else R.drawable.pill_plain
        views.setImageViewResource(R.id.pill, pill)
        views.setInt(R.id.pill, "setColorFilter", color)
        if (pictures != null) {
            showImages(views, pictures, timeAtRight)
            return views
        }
        // With Choose and everything off, a row is its title and location. With the time on the right, the
        // time or the label stands at the end of the title's first line, in `time_right`; a row is drawn over
        // an earlier one, so both views are set
        views.show(R.id.time, !timeAtRight && shownTime.isNotEmpty())
        views.setTextViewText(R.id.time, if (timeAtRight) "" else shownTime)
        views.setTextColor(R.id.time, detailColor(today))
        views.show(R.id.time_right, timeAtRight && shownTime.isNotEmpty())
        views.setTextViewText(R.id.time_right, if (timeAtRight) shownTime else "")
        views.setTextColor(R.id.time_right, detailColor(today))
        views.setTextViewText(R.id.title, title)
        views.setTextColor(R.id.title, TEXT)
        views.show(R.id.location, location != null)
        views.setTextViewText(R.id.location, location.orEmpty())
        views.setTextColor(R.id.location, detailColor(today))
        views.setInt(R.id.location, "setMaxLines", locationLines(textScale, narrow))
        return views
    }

    /** The texts of an event's row as images. */
    private class RowImages(val time: Bitmap?, val title: Bitmap, val location: Bitmap?)

    /**
     * Draws an event's texts for a list [widthDp] wide, each at the width that its text view would have in the
     * row's layout. [time] stands where [timeAtRight] says.
     */
    private fun rowImages(
        title: String,
        time: CharSequence,
        location: String?,
        detail: Int,
        oneLine: Boolean,
        timeAtRight: Boolean,
        widthDp: Int,
    ): RowImages {
        val narrow = size.narrow
        val scale = look.eventText / 100f
        // The card: the list's padding, the card's margins and padding and the pill are beside it. 2 dp spare,
        // for what Android rounds
        var width = px(widthDp) - px(2 * 2) - px(2 * 10) -
            context.px(cardStart()) - context.px(cardEnd(oneLine)) - px(16) - px(2)
        if (!oneLine) width -= px(if (narrow) 2 else 6)
        // The room that an image has at each side of its text, as textImage rounds it
        val room = context.px(3f)
        fun draw(text: CharSequence, sizeSp: Float, color: Int, maxWidth: Int, lines: TextLines = TextLines()) =
            textImage(context, images, text, sizeSp * scale, 0f, color, maxWidth, shadow, lines = lines)

        val titleWidth: Int
        val timeImage: Bitmap?
        if (oneLine) {
            val most = px(size.widthDp * 2 / 5)
            val least = if (settings.time.right) 0 else context.px(TIME_WIDTH_SP * textScale)
            timeImage = time.takeIf { it.isNotEmpty() }?.let {
                draw(it, DETAIL_SP, detail, most, TextLines(minWidth = if (timeAtRight) 0 else least.coerceAtMost(most)))
            }
            // 8 dp before the title, and 6 dp between it and the time
            titleWidth = width - px(8) - (timeImage?.let { px(6) + it.width - 2 * room } ?: 0)
        } else if (timeAtRight) {
            // On the title's baseline, as the two text views would be
            val onTitle = TextLines(baseline = chakraBaseline(context, TITLE_SP * scale))
            timeImage = time.takeIf { it.isNotEmpty() }?.let { draw(it, DETAIL_SP, detail, width, onTitle) }
            titleWidth = width - (timeImage?.let { px(6) + it.width - 2 * room } ?: 0)
        } else {
            timeImage = time.takeIf { it.isNotEmpty() }?.let { draw(it, DETAIL_SP, detail, width) }
            titleWidth = width
        }
        val titleLines = if (oneLine) TextLines(maxLines = 1) else TextLines(hyphen = narrow)
        val titleImage = draw(title, TITLE_SP, TEXT, titleWidth, titleLines)
        val locationImage = location?.let {
            draw(it, DETAIL_SP, detail, width, TextLines(maxLines = locationLines(textScale, narrow)))
        }
        return RowImages(timeImage, titleImage, locationImage)
    }

    /** Shows [pictures] in a row of a `_drawn` layout. A row is drawn over an earlier one, so each view is set. */
    private fun showImages(views: RemoteViews, pictures: RowImages, timeAtRight: Boolean) {
        listOf(R.id.time, R.id.time_right, R.id.title, R.id.location).forEach { views.show(it, false) }
        views.show(R.id.time_image, !timeAtRight && pictures.time != null)
        views.show(R.id.time_right_image, timeAtRight && pictures.time != null)
        pictures.time?.let { views.setImageViewBitmap(if (timeAtRight) R.id.time_right_image else R.id.time_image, it) }
        views.show(R.id.title_box, true)
        views.show(R.id.title_image, true)
        views.setImageViewBitmap(R.id.title_image, pictures.title)
        views.show(R.id.location_image, pictures.location != null)
        pictures.location?.let { views.setImageViewBitmap(R.id.location_image, it) }
    }

    /**
     * Returns what [draw] draws when the update's images then keep within their limit, else null, and the
     * images that it added are dropped.
     */
    private fun <T> capped(draw: () -> T): T? {
        if (budget.full) return null
        val before = images.size
        val drawn = draw()
        if (budget.take(images.values.sumOf { it.allocationByteCount.toLong() })) return drawn
        images.keys.drop(before).forEach(images::remove)
        return null
    }

    /** The room in dp at the start of a plain row's card. */
    private fun cardStart(): Float = if (size.narrow) 2f else CARD_START

    /** The room in dp at the end of a plain row's card. */
    private fun cardEnd(oneLine: Boolean): Float = when {
        oneLine -> SHORT_END
        size.narrow -> 8f
        else -> CARD_END
    }

    /**
     * Gives a plain row's card the space that is set, and its texts their size. A narrow row's text gets 14 dp
     * more room than `widget_event_body.xml` gives: 8 at the start and 6 at the end.
     */
    private fun sizeCard(views: RemoteViews, oneLine: Boolean) {
        val narrow = size.narrow
        val start = cardStart()
        val end = cardEnd(oneLine)
        val ends = context.px(paddingDp(if (oneLine) SHORT_ENDS else CARD_ENDS, look.space))
        // RemoteViews sets a padding by left and right, not by start and end
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val left = context.px(if (rtl) end else start)
        val right = context.px(if (rtl) start else end)
        views.setViewPadding(R.id.card, left, ends, right, ends)
        if (narrow) views.setViewLayoutMargin(R.id.texts, RemoteViews.MARGIN_START, 2f, TypedValue.COMPLEX_UNIT_DIP)

        val gap = gapDp(CARD_GAP, look.space)
        for (side in listOf(RemoteViews.MARGIN_TOP, RemoteViews.MARGIN_BOTTOM)) {
            views.setViewLayoutMargin(R.id.card, side, gap, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutMargin(R.id.card_fill, side, gap, TypedValue.COMPLEX_UNIT_DIP)
            // The glow's border stands 5 dp inside its image, so the image keeps that far around the card. The
            // image of today's line has the same room around it
            views.setViewLayoutMargin(R.id.glow, side, gap - CARD_GAP, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutMargin(R.id.today_line, side, gap - CARD_GAP, TypedValue.COMPLEX_UNIT_DIP)
        }
        // With the time on the right a full row's card may be lower: the row with its gaps is 44 dp, and the
        // pill no longer holds the card up
        val timeRight = settings.time.right
        val height = if (timeRight && !oneLine) rightCardHeightDp(2 * gap)
        else cardHeightDp(if (oneLine) SHORT_HEIGHT else CARD_HEIGHT, look.space, 2 * gap)
        views.setInt(R.id.card, "setMinimumHeight", context.px(height))
        if (!oneLine) views.setInt(R.id.pill, "setMinimumHeight", context.px(if (timeRight) 0f else PILL_MIN_HEIGHT))
        if (oneLine) views.setInt(R.id.time, "setMinimumWidth", context.px(if (timeRight) 0f else TIME_WIDTH_SP * textScale))

        val scale = look.eventText / 100f
        views.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, TITLE_SP * scale)
        views.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_SP, DETAIL_SP * scale)
        views.setTextViewTextSize(R.id.time_right, TypedValue.COMPLEX_UNIT_SP, DETAIL_SP * scale)
        // The one-line row has no location: Android skips it there
        views.setTextViewTextSize(R.id.location, TypedValue.COMPLEX_UNIT_SP, DETAIL_SP * scale)
    }

    /**
     * Puts [label] after the time, as part of the same text: when they don't fit side by side, the label moves
     * below the time. In a narrow row it always starts its own line.
     */
    private fun withLabel(time: String, label: String): CharSequence =
        // A narrow row's label can break, so after the time on one line it would split there
        SpannableStringBuilder(time).append(if (size.narrow) "\n" else "  ").append(filledLabel(label))

    /** Returns [label] in dark text on the style's colour. */
    private fun filledLabel(label: String): CharSequence {
        // Non-breaking spaces keep the label in one piece, with its padding. A narrow row with large text can be
        // too short for one piece, so there it breaks between its words, not inside one
        val inside = if (size.narrow) ' ' else '\u00A0'
        val text = SpannableStringBuilder().append('\u00A0').append(label.replace(' ', inside)).append('\u00A0')
        listOf(BackgroundColorSpan(style.nowFill), ForegroundColorSpan(style.nowText), RelativeSizeSpan(0.9f))
            .forEach { text.setSpan(it, 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return text
    }

    private fun px(dp: Int): Int = context.dp(dp)

    private fun date(day: LocalDate): String = day.format(dates)

    private fun layout(id: Int) = RemoteViews(context.packageName, id)

    private fun activity(opens: Class<*>): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, opens), PendingIntent.FLAG_IMMUTABLE)

    private fun editScreen(): PendingIntent = PendingIntent.getActivity(
        context,
        widget.id,
        // The two flags: an Edit screen left open for another widget would else come back as it was, because
        // Android does not compare the widget's ID
        Intent(context, EditActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
