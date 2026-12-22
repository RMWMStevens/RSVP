package dev.roelstevens.rsvp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt

/** What a row of a style with plates shows. [column] holds the time column's lines, empty without a time. */
class PlatedEvent(
    val title: String,
    val shown: RowTime,
    val column: List<String>,
    val location: String?,
    /** The event's colour, with an alpha value. */
    val color: Int,
    val today: Boolean,
    /** Whether it is the first or the last event under its heading. */
    val first: Boolean,
    val last: Boolean,
)

/** Returns [label] in [color] on [fill]. */
fun filledLabel(label: String, fill: Int, color: Int): CharSequence {
    // Non-breaking spaces keep the label in one piece, with its padding
    val text = SpannableStringBuilder().append('\u00A0').append(label.replace(' ', '\u00A0')).append('\u00A0')
    listOf(BackgroundColorSpan(fill), ForegroundColorSpan(color), RelativeSizeSpan(0.9f))
        .forEach { text.setSpan(it, 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    return text
}

/**
 * Draws the parts of a widget in a style with [plates]. Rows are reused and a widget is drawn over the one
 * before it, so each part sets everything that differs between these styles.
 */
class PlatedViews(
    private val context: Context,
    private val plates: Plates,
    private val size: WidgetSize,
    private val images: MutableMap<Any, Bitmap>,
) {
    private val colors = plates.colors
    private val locale = context.resources.configuration.locales[0]

    // A narrow top bar gets less room around its parts, so that the date keeps a place beside a long label
    private val edge = if (size.narrow) 6 else 10
    private val datePadding = if (size.narrow) 6 else 16
    private val barMargin = if (size.narrow) 6 else 12
    private val barStart = if (size.narrow) 10 else 20
    private val barEnd = if (size.narrow) 4 else 6
    private val gap = if (size.narrow) 2 else 8

    /** The width in dp that the top bar holds besides the date and the label button. */
    val besideDateDp: Int = when (plates.dateKind) {
        // The bar's margins, the space before the date and after it, the image after it and the refresh button
        DateKind.BAR -> 2 * barMargin + barStart + barEnd + 1 + 48
        // The space around the date's plate and the refresh button, the image after the date and a gap
        DateKind.FLAPS -> edge + 1 + 48 + edge + gap
        DateKind.GRADIENT, DateKind.TEXT -> edge + 2 * datePadding + 1 + 48 + edge + gap
    }

    fun background(views: RemoteViews) {
        views.setImageViewResource(R.id.background_image, plates.background)
        views.setColor(R.id.background_image, "setColorFilter", colors.bg)
    }

    /** Sets the top bar's sizes, plates and refresh button. The date is set by [date]. */
    fun header(views: RemoteViews) {
        val bar = plates.dateKind == DateKind.BAR
        val margin = barMargin.toFloat()
        margins(views, R.id.header, if (bar) Space(margin, 4f, margin, 0f) else Space(0f, 0f))
        views.setInt(R.id.header, "setMinimumHeight", px(if (bar) 64f else 56f))
        views.setInt(R.id.header, "setBackgroundResource", if (bar) plates.headPlate else 0)

        views.setViewLayoutMargin(R.id.date_tap, RemoteViews.MARGIN_START, if (bar) 0f else edge.toFloat(), DIP)
        views.setInt(R.id.date_tap, "setBackgroundResource", plates.datePlate)
        val start = when (plates.dateKind) {
            DateKind.BAR -> barStart
            DateKind.FLAPS -> 0
            DateKind.GRADIENT, DateKind.TEXT -> datePadding
        }
        views.setViewPadding(R.id.date_tap, px(start.toFloat()), 0, px((if (bar) barEnd else start).toFloat()), 0)

        views.setViewLayoutMargin(R.id.refresh, RemoteViews.MARGIN_END, if (bar) 0f else edge.toFloat(), DIP)
        views.setInt(R.id.refresh, "setBackgroundResource", plates.refreshPlate)
        views.setImageViewResource(R.id.refresh_icon, plates.refreshIcon)
        views.setColor(R.id.refresh_icon, "setColorFilter", colors.icon)
        // The icon stands high on Sunset's sun, above its cuts
        val lift = if (plates.dateKind == DateKind.GRADIENT) 10f else 0f
        views.setViewLayoutMargin(R.id.refresh_icon, RemoteViews.MARGIN_BOTTOM, lift, DIP)
        views.setColorStateList(R.id.refresh_ring, "setIndeterminateTintList", colors.icon)
        views.setInt(R.id.refresh_ring, "setBackgroundResource", 0)
    }

    /** Sets the label button's plate and colour; `widget_body.xml` has its sizes. */
    fun labelButton(views: RemoteViews) {
        views.setInt(R.id.label_text, "setBackgroundResource", plates.buttonPlate)
        views.setColor(R.id.label_text, "setTextColor", colors.buttonText)
    }

    /** Returns the words of a date's flaps, or the date as the style writes it. */
    fun written(date: String): String = when (plates.dateKind) {
        DateKind.BAR -> date.replace(",", "").lowercase(locale)
        DateKind.FLAPS -> date.replace(",", "").uppercase(locale)
        DateKind.GRADIENT, DateKind.TEXT -> date
    }

    /** Takes the date's plate away, for a top bar without room for a date. */
    fun noDate(views: RemoteViews) = views.setInt(R.id.date_tap, "setBackgroundResource", 0)

    /** Returns the width in dp of [date], as [written], at [sizeSp]. [measure] measures a text. */
    fun dateWidth(date: String, sizeSp: Float, measure: (String, Float, Typeface) -> Int): Int = when (plates.dateKind) {
        DateKind.FLAPS -> flapWidthDp(context, date.split(' '), sizeSp, size.narrow)
        DateKind.GRADIENT -> measure(date, sizeSp, context.resources.getFont(R.font.chakra_petch))
        DateKind.TEXT, DateKind.BAR -> measure(date, sizeSp, dateFace())
    }

    private fun dateFace(): Typeface = when {
        plates.dateKind == DateKind.BAR -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        plates.titleBold -> Typeface.create(plates.titleFont, Typeface.BOLD)
        else -> Typeface.create(plates.titleFont, Typeface.NORMAL)
    }

    /** Shows [date], as [written], at [sizeSp] in the date's place, at most [room] dp wide. */
    fun date(views: RemoteViews, date: String, sizeSp: Float, room: Int) {
        val image = plates.dateKind == DateKind.GRADIENT || plates.dateKind == DateKind.FLAPS
        views.show(R.id.date, false)
        views.show(R.id.date_image, image)
        views.show(R.id.date_text, !image)
        when (plates.dateKind) {
            DateKind.GRADIENT -> {
                val bitmap = textImage(
                    context, images, date, sizeSp, DATE_SPACING, context.getColor(colors.date), pxInt(room),
                    shadow = false, gradient = SUNSET_DATE,
                )
                views.setImageViewBitmap(R.id.date_image, bitmap)
                dateMargins(views, -3f)
            }
            DateKind.FLAPS -> {
                val bitmap = flapImage(
                    context, images, date.split(' '), sizeSp, context.getColor(colors.date),
                    context.getColor(R.color.board_plate), size.narrow,
                )
                views.setImageViewBitmap(R.id.date_image, bitmap)
                dateMargins(views, 0f)
            }
            DateKind.TEXT, DateKind.BAR -> {
                val family = if (plates.dateKind == DateKind.BAR) "sans-serif-light" else plates.titleFont
                views.setTextViewText(R.id.date_text, styled(date, family, plates.titleBold))
                views.setTextViewTextSize(R.id.date_text, TypedValue.COMPLEX_UNIT_SP, sizeSp)
                views.setColor(R.id.date_text, "setTextColor", colors.date)
            }
        }
    }

    private fun dateMargins(views: RemoteViews, side: Float) {
        views.setViewLayoutMargin(R.id.date_image, RemoteViews.MARGIN_START, side, DIP)
        views.setViewLayoutMargin(R.id.date_image, RemoteViews.MARGIN_END, side, DIP)
    }

    /** Puts [text] on the style's plate, in the message's place. */
    fun message(views: RemoteViews, text: CharSequence) {
        val bar = plates.dateKind == DateKind.BAR
        val margin = if (bar) barMargin else edge
        margins(views, R.id.message, Space(margin.toFloat(), if (bar) 2f else 3f))
        views.setInt(R.id.message, "setBackgroundResource", plates.messagePlate)
        tint(views, R.id.message, plates.messageTint)
        val side = if (size.narrow) 8f else 12f
        val start = if (bar && !size.narrow) 20f else side
        views.setViewPadding(R.id.message, px(start), px(4f), px(side), px(4f))
        views.setInt(R.id.message, "setGravity", Gravity.CENTER_VERTICAL)
        views.setTextViewText(R.id.message, styled(text, plates.titleFont, plates.titleBold))
        views.setColor(R.id.message, "setTextColor", colors.title)
    }

    /** Returns a day heading that shows [text], for a list [widthDp] wide. */
    fun heading(text: String, widthDp: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_plate_heading)
        val shown = when (plates.headCase) {
            HeadingCase.AS_WRITTEN -> text
            HeadingCase.UPPER -> text.uppercase(locale)
            HeadingCase.LOWER -> text.lowercase(locale)
        }
        val image = plates.dateKind == DateKind.GRADIENT
        val caps = plates.dateKind == DateKind.FLAPS
        views.show(R.id.heading_image, image)
        views.show(R.id.heading_text, !image && !caps)
        views.show(R.id.heading_caps, caps)
        val bar = plates.dateKind == DateKind.BAR
        val padding = if (bar && size.narrow) Space(14f, 2f, 8f, 4f) else plates.headPadding
        // The image has 3 dp of room around its letters
        val room = if (image) 3f else 0f
        views.setInt(R.id.heading_plate, "setBackgroundResource", plates.headPlate)
        views.setViewPadding(
            R.id.heading_plate,
            px(padding.start - room), px(padding.top - room), px(padding.end - room), px(padding.bottom - room),
        )
        val sizeSp = if (size.narrow) plates.narrowHeadSp else plates.headSp
        if (image) {
            val width = pxInt(widthDp - 20 - (padding.start + padding.end).roundToInt() + 6)
            val bitmap = textImage(
                context, images, shown, sizeSp, 0.12f, context.getColor(colors.head), width, shadow = false,
            )
            views.setImageViewBitmap(R.id.heading_image, bitmap)
        } else {
            val id = if (caps) R.id.heading_caps else R.id.heading_text
            views.setTextViewText(id, styled(shown, plates.headFont))
            views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sizeSp)
            views.setColor(id, "setTextColor", colors.head)
        }
        return views
    }

    /**
     * Returns an event's row. With [oneLine] it is the today widget's short row. With [beside] the time stands
     * in a column beside the title, when the style has one.
     */
    fun row(event: PlatedEvent, oneLine: Boolean, beside: Boolean): RemoteViews {
        val layout = when {
            oneLine -> R.layout.widget_plate_short
            size.narrow -> R.layout.widget_plate_row_narrow
            else -> R.layout.widget_plate_row
        }
        val views = RemoteViews(context.packageName, layout)
        card(views, event, oneLine)
        bar(views, event, oneLine)
        if (oneLine) shortTexts(views, event) else texts(views, event, beside && plates.beside)
        views.show(R.id.edge, event.today && plates.todayEdge != 0)
        if (plates.todayEdge != 0) views.setImageViewResource(R.id.edge, plates.todayEdge)
        return views
    }

    private fun card(views: RemoteViews, event: PlatedEvent, oneLine: Boolean) {
        val cards = plates.cards
        val drawable = when {
            !plates.grouped -> if (event.today) cards.today else cards.later
            event.first && event.last -> R.drawable.card_material_single
            event.first -> R.drawable.card_material_first
            event.last -> R.drawable.card_material_last
            else -> R.drawable.card_material_middle
        }
        val tint = if (event.today) cards.tintToday else cards.tintLater
        // A ticket's paper is the card under its texts only: the stub beside it is in the event's colour
        val on = if (plates.stub) R.id.paper else R.id.card
        views.setInt(R.id.card, "setBackgroundResource", 0)
        views.setInt(R.id.paper, "setBackgroundResource", 0)
        views.setInt(on, "setBackgroundResource", drawable)
        tint(views, on, tint)
        views.show(R.id.dots, plates.stub)
        val padding = if (oneLine) plates.shortCardPadding else plates.cardPadding
        val narrow = size.narrow
        // A ticket's room is around its texts, in [texts]
        views.setViewPadding(
            R.id.card,
            px(if (narrow) minOf(padding.start, 8f) else padding.start), 0,
            px(if (narrow) minOf(padding.end, 8f) else padding.end), 0,
        )
        // The first and the last card of a group stand 4 dp from what is around it
        val gap = plates.rowGap
        val top = if (plates.grouped && event.first) 4f else gap.top
        val bottom = if (plates.grouped && event.last) 4f else gap.bottom
        margins(views, R.id.card, Space(gap.start, top, gap.end, bottom))
        if (plates.todayEdge != 0) margins(views, R.id.edge, Space(gap.start, top, gap.end, bottom))
        val height = if (oneLine) plates.shortMinHeight else 56
        views.setInt(R.id.card, "setMinimumHeight", px(height.toFloat()))
    }

    private fun bar(views: RemoteViews, event: PlatedEvent, oneLine: Boolean) {
        val bar = plates.bar
        views.show(R.id.mark, bar != null)
        if (bar == null) return
        val narrow = size.narrow
        views.setViewLayoutWidth(R.id.mark, if (narrow) bar.narrowWidth else bar.width, DIP)
        val padding = if (oneLine) plates.shortCardPadding else plates.cardPadding
        val ends = if (bar.fullHeight) 0f else padding.top + bar.inset
        margins(views, R.id.mark, Space(bar.start, ends, if (narrow) bar.narrowGap else bar.gap, ends))
        views.setImageViewResource(R.id.bar, bar.fill)
        views.setInt(R.id.bar, "setColorFilter", event.color)
        views.setImageViewResource(R.id.bar_edge, if (event.today) bar.edge else bar.edgeLater)
    }

    private fun texts(views: RemoteViews, event: PlatedEvent, beside: Boolean) {
        val padding = plates.cardPadding
        val detail = if (event.today) colors.detail else colors.detailLater
        val column = beside && event.column.isNotEmpty()
        views.show(R.id.column, plates.stub || column)
        views.show(R.id.column_start, column)
        views.show(R.id.column_end, column && event.column.size > 1)
        views.setInt(R.id.column, "setBackgroundResource", if (plates.stub) R.drawable.ticket_stub else 0)
        if (plates.stub) {
            views.setColorStateList(R.id.column, "setBackgroundTintList", ColorStateList.valueOf(event.color))
        }
        // A stub without a time is a plain band
        val side = if (plates.stub && column) 10f else 0f
        val ends = if (column) padding.top else 0f
        views.setViewPadding(R.id.column, px(side), px(if (plates.stub) 6f else ends), px(side), px(if (plates.stub) 6f else ends))
        val width = when {
            !plates.stub -> 42f
            column -> 66f
            else -> 16f
        }
        views.setInt(R.id.column, "setMinimumWidth", px(width))
        views.setViewLayoutMargin(R.id.column, RemoteViews.MARGIN_END, if (plates.stub) 0f else 12f, DIP)
        if (column) {
            val start = event.column.first()
            views.setTextViewText(R.id.column_start, styled(start, plates.headFont))
            views.setTextViewText(R.id.column_end, styled(event.column.drop(1).joinToString("\n"), plates.textFont))
            for (id in listOf(R.id.column_start, R.id.column_end)) {
                if (plates.stub) views.setTextColor(id, onColor(event.color)) else views.setColor(id, "setTextColor", detail)
            }
        }

        // The column has the time already: the line above the title then only has the label
        val time = event.shown.time.takeIf { !column }
        val line = SpannableStringBuilder()
        time?.let { line.append(it) }
        event.shown.label?.let {
            if (line.isNotEmpty()) line.append("  ")
            line.append(nowLabel(it, event.today))
        }
        views.show(R.id.time, line.isNotEmpty())
        views.setTextViewText(R.id.time, styled(line, plates.textFont))
        views.setColor(R.id.time, "setTextColor", detail)
        views.setTextViewText(R.id.title, styled(event.title, plates.titleFont, plates.titleBold))
        views.setColor(R.id.title, "setTextColor", if (event.today) colors.title else colors.titleLater)
        views.show(R.id.location, event.location != null)
        views.setTextViewText(R.id.location, styled(event.location.orEmpty(), plates.textFont))
        views.setColor(R.id.location, "setTextColor", detail)
        val paper = if (plates.stub) (if (size.narrow) 8f else 12f) else 0f
        views.setViewPadding(R.id.texts, px(paper), px(padding.top), px(paper), px(padding.bottom))
    }

    private fun shortTexts(views: RemoteViews, event: PlatedEvent) {
        val padding = plates.shortCardPadding
        val shown = event.shown
        val both = listOfNotNull(shown.label, shown.time).joinToString(" ")
        val time: CharSequence = when {
            // On a stub the label is plain text in the stub's colour
            plates.stub -> both
            shown.label == null -> shown.time.orEmpty()
            shown.time == null -> nowLabel(shown.label, event.today)
            else -> SpannableStringBuilder(shown.time).append("  ").append(nowLabel(shown.label, event.today))
        }
        views.show(R.id.time, plates.stub || time.isNotEmpty())
        views.setTextViewText(R.id.time, styled(time, plates.textFont))
        views.setInt(R.id.time, "setBackgroundResource", if (plates.stub) R.drawable.ticket_stub else 0)
        if (plates.stub) {
            views.setColorStateList(R.id.time, "setBackgroundTintList", ColorStateList.valueOf(event.color))
            views.setTextColor(R.id.time, onColor(event.color))
        } else {
            views.setColor(R.id.time, "setTextColor", if (event.today) colors.detail else colors.detailLater)
        }
        val side = if (plates.stub && time.isNotEmpty()) 10f else 0f
        views.setViewPadding(R.id.time, px(side), px(padding.top), px(side), px(padding.bottom))
        val width = when {
            !plates.stub -> 46f
            time.isNotEmpty() -> 66f
            else -> 16f
        }
        views.setInt(R.id.time, "setMinimumWidth", px(width))
        views.setTextViewText(R.id.title, styled(event.title, plates.titleFont, plates.titleBold))
        views.setColor(R.id.title, "setTextColor", if (event.today) colors.title else colors.titleLater)
        val paper = if (plates.stub) 12f else 0f
        val start = if (plates.stub) paper else 8f
        views.setViewPadding(R.id.title, px(start), px(padding.top), px(paper), px(padding.bottom))
    }

    private fun nowLabel(label: String, today: Boolean): CharSequence = filledLabel(
        label,
        context.getColor(if (today) colors.nowFill else colors.nowFillLater),
        context.getColor(if (today) colors.nowText else colors.nowTextLater),
    )

    /** Returns [text] in the font [family], which a home screen knows, unlike an app's own font. */
    private fun styled(text: CharSequence, family: String, bold: Boolean = false): CharSequence =
        SpannableStringBuilder(text).apply {
            setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            if (bold) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        }

    /** Tints the background of view [id] with the colour [res], or not at all for 0. */
    private fun tint(views: RemoteViews, id: Int, res: Int) {
        if (res == 0) {
            views.setColorStateList(id, "setBackgroundTintList", null as ColorStateList?)
        } else {
            views.setColorStateList(id, "setBackgroundTintList", res)
        }
    }

    private fun margins(views: RemoteViews, id: Int, space: Space) {
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_START, space.start, DIP)
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, space.top, DIP)
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_END, space.end, DIP)
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, space.bottom, DIP)
    }

    private fun pxInt(dp: Int): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private fun px(dp: Float): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private fun RemoteViews.show(id: Int, shown: Boolean) = setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private companion object {
        const val DIP = TypedValue.COMPLEX_UNIT_DIP
    }
}
