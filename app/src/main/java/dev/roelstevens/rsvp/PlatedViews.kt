package dev.roelstevens.rsvp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews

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

/**
 * Draws the parts of a widget in a style with [plates]. Rows are reused and a widget is drawn over the one
 * before it, so each part sets everything that differs between these styles.
 */
class PlatedViews(
    private val context: Context,
    private val plates: Plates,
    private val size: WidgetSize,
    private val images: MutableMap<Any, Bitmap>,
    private val look: Look,
) {
    private val colors = plates.colors
    private val locale = context.resources.configuration.locales[0]

    /** How large an event's texts are, with the phone's text size. */
    private val textScale = look.textScale(context.resources.configuration.fontScale)

    // The room above and below a card's texts, at the space that is set
    private val cardPadding = spaced(plates.cardPadding)
    private val shortPadding = spaced(plates.shortCardPadding)

    // A tight top bar gets less room around its parts, so that the date keeps a place beside a long label
    private val tight = size.widthDp < TIGHT_BAR_BELOW_DP
    private val edge = if (tight) 6 else 10
    private val datePadding = if (tight) 6 else 16
    private val barMargin = if (tight) 6 else 12
    private val barStart = if (tight) 10 else 20
    private val barEnd = if (tight) 4 else 6
    private val gap = if (tight) 2 else 8
    private val refreshDp = if (SHOW_REFRESH) 48 else 0

    /** The width in dp that the top bar holds besides the date and the label button. */
    val besideDateDp: Int = when (plates.dateKind) {
        // The bar's margins, the space before the date and after it, the image after it and the refresh button
        DateKind.BAR -> 2 * barMargin + barStart + barEnd + 1 + refreshDp
        // The space around the date, the image after it, the refresh button, the end margin and a gap
        DateKind.FLAPS -> edge + 1 + refreshDp + edge + gap
        DateKind.GRADIENT, DateKind.TEXT -> edge + 2 * datePadding + 1 + refreshDp + edge + gap
    }

    /** The margin the label button keeps at the end of the bar when the refresh button is hidden. */
    val endMarginDp: Float get() = if (plates.dateKind == DateKind.BAR) 0f else edge.toFloat()

    fun background(views: RemoteViews) {
        views.setImageViewResource(R.id.background_image, plates.background)
        views.setColor(R.id.background_image, "setColorFilter", colors.bg)
    }

    /** Sets the top bar's sizes, plates and date place. The refresh button is set by [refreshButton]. */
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
    }

    /** Sets the refresh button's plate, icon and ring. */
    fun refreshButton(views: RemoteViews) {
        val bar = plates.dateKind == DateKind.BAR
        views.setViewLayoutMargin(R.id.refresh, RemoteViews.MARGIN_END, if (bar) 0f else edge.toFloat(), DIP)
        views.setInt(R.id.refresh, "setBackgroundResource", plates.refreshPlate)
        views.setImageViewResource(R.id.refresh_icon, plates.refreshIcon)
        views.setColor(R.id.refresh_icon, "setColorFilter", colors.icon)
        views.setViewLayoutMargin(R.id.refresh_icon, RemoteViews.MARGIN_BOTTOM, plates.iconLift, DIP)
        views.setViewLayoutMargin(R.id.refresh_ring, RemoteViews.MARGIN_BOTTOM, plates.iconLift, DIP)
        views.setColorStateList(R.id.refresh_ring, "setIndeterminateTintList", colors.icon)
        views.setInt(R.id.refresh_ring, "setBackgroundResource", 0)
    }

    /** Sets the label button's plate and colour; `widget_body.xml` has its sizes. */
    fun labelButton(views: RemoteViews) {
        views.setInt(R.id.label_text, "setBackgroundResource", plates.buttonPlate)
        views.setColor(R.id.label_text, "setTextColor", colors.buttonText)
    }

    /** Returns the date as the style writes it. */
    fun written(date: String): String = plates.dateKind.written(date, locale)

    /** Takes the date's plate away, for a top bar without room for a date. */
    fun noDate(views: RemoteViews) = views.setInt(R.id.date_tap, "setBackgroundResource", 0)

    /** The date's text size at normal font size. */
    val dateSp: Float = plates.dateSp * look.dateText / 100

    /** Returns the width in dp of [date], as [written], at [sizeSp]. */
    fun dateWidth(date: String, sizeSp: Float): Int = when (plates.dateKind) {
        DateKind.FLAPS -> flapWidthDp(context, date.split(' '), sizeSp, tight)
        // Only the gradient date is drawn with room between its letters
        DateKind.GRADIENT ->
            context.textWidthDp(date, sizeSp, DATE_SPACING, context.resources.getFont(R.font.chakra_petch))
        DateKind.TEXT, DateKind.BAR -> context.textWidthDp(date, sizeSp, 0f, dateFace())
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
                    context, images, date, sizeSp, DATE_SPACING, context.getColor(colors.date), px(room.toFloat()),
                    shadow = false, gradient = SUNSET_DATE,
                )
                views.setImageViewBitmap(R.id.date_image, bitmap)
                dateMargins(views, -3f)
            }
            DateKind.FLAPS -> {
                val bitmap = flapImage(
                    context, images, date.split(' '), sizeSp, context.getColor(colors.date),
                    context.getColor(R.color.board_plate), tight,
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
        val shown = plates.headCase.written(text, locale)
        val image = plates.dateKind == DateKind.GRADIENT
        val caps = plates.dateKind == DateKind.FLAPS
        views.show(R.id.heading_image, image)
        views.show(R.id.heading_text, !image && !caps)
        views.show(R.id.heading_caps, caps)
        val padding = if (size.narrow) plates.narrowHeadPadding else plates.headPadding
        // The image has 3 dp of room around its letters
        val room = if (image) 3f else 0f
        views.setInt(R.id.heading_plate, "setBackgroundResource", plates.headPlate)
        views.setViewPadding(
            R.id.heading_plate,
            px(padding.start - room), px(padding.top - room), px(padding.end - room), px(padding.bottom - room),
        )
        val sizeSp = if (size.narrow) plates.narrowHeadSp else plates.headSp
        if (image) {
            // 24 dp: the list's padding and the row's
            val width = px(widthDp - 24 - padding.start - padding.end)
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
     * Returns an event's row. With [oneLine] it is the today widget's short row. [right] says the time stands
     * on the right of the title: at the end of its first line when [timeAtRight], else above the title; the
     * time column then holds no time. Without [right], [roomy] says there is room for the time column beside
     * the title, when the style has one. [widthDp] is the width of the row's list.
     */
    fun row(
        event: PlatedEvent,
        oneLine: Boolean,
        right: Boolean,
        timeAtRight: Boolean,
        roomy: Boolean,
        widthDp: Int,
    ): RemoteViews {
        val layout = when {
            oneLine -> R.layout.widget_plate_short
            size.narrow -> R.layout.widget_plate_row_narrow
            else -> R.layout.widget_plate_row
        }
        val views = RemoteViews(context.packageName, layout)
        card(views, event, oneLine, right)
        bar(views, event, oneLine)
        if (oneLine) shortTexts(views, event, right) else texts(views, event, right, timeAtRight, roomy, widthDp)
        views.show(R.id.edge, event.today && plates.todayEdge != 0)
        if (plates.todayEdge != 0) views.setImageViewResource(R.id.edge, plates.todayEdge)
        return views
    }

    private fun card(views: RemoteViews, event: PlatedEvent, oneLine: Boolean, right: Boolean) {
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
        views.setInt(R.id.card, "setBackgroundResource", if (plates.stub) 0 else drawable)
        views.setInt(R.id.paper, "setBackgroundResource", if (plates.stub) drawable else 0)
        tint(views, on, tint)
        views.show(R.id.dots, plates.stub)
        val padding = if (oneLine) shortPadding else cardPadding
        val narrow = size.narrow
        // A ticket's room is around its texts, in [texts]
        views.setViewPadding(
            R.id.card,
            px(if (narrow) minOf(padding.start, 8f) else padding.start), 0,
            px(if (narrow) minOf(padding.end, 8f) else padding.end), 0,
        )
        // The first and the last card of a group stand 4 dp from what is around it
        val gap = plates.rowGap
        val top = gapDp(if (plates.grouped && event.first) 4f else gap.top, look.space)
        val bottom = gapDp(if (plates.grouped && event.last) 4f else gap.bottom, look.space)
        margins(views, R.id.card, Space(gap.start, top, gap.end, bottom))
        if (plates.todayEdge != 0) margins(views, R.id.edge, Space(gap.start, top, gap.end, bottom))
        // With the time on the right a full row's card may be lower: the row with its gaps is 44 dp
        val minimum = if (right && !oneLine) rightCardHeightDp(top + bottom)
        else cardHeightDp(if (oneLine) plates.shortMinHeight else 56, look.space, top + bottom)
        views.setInt(R.id.card, "setMinimumHeight", px(minimum))
    }

    private fun bar(views: RemoteViews, event: PlatedEvent, oneLine: Boolean) {
        val bar = plates.bar
        views.show(R.id.mark, bar != null)
        if (bar == null) return
        val narrow = size.narrow
        views.setViewLayoutWidth(R.id.mark, if (narrow) bar.narrowWidth else bar.width, DIP)
        val padding = if (oneLine) shortPadding else cardPadding
        val ends = if (bar.fullHeight) 0f else padding.top + bar.inset
        margins(views, R.id.mark, Space(bar.start, ends, if (narrow) bar.narrowGap else bar.gap, ends))
        views.setImageViewResource(R.id.bar, bar.fill)
        views.setInt(R.id.bar, "setColorFilter", event.color)
        views.setImageViewResource(R.id.bar_edge, if (event.today) bar.edge else bar.edgeLater)
    }

    /**
     * [right] says the time stands on the right of the title: at the end of its first line when [timeAtRight],
     * else above the title. Without [right], [roomy] says there is room for the time beside the title; without
     * it, or when the two don't fit, the label goes under the time.
     */
    private fun texts(views: RemoteViews, event: PlatedEvent, right: Boolean, timeAtRight: Boolean, roomy: Boolean, widthDp: Int) {
        val padding = cardPadding
        val detail = if (event.today) colors.detail else colors.detailLater
        val column = roomy && plates.beside && event.column.isNotEmpty()
        views.show(R.id.column, plates.stub || column)
        views.show(R.id.column_start, column)
        views.show(R.id.column_end, column && event.column.size > 1)
        views.setInt(R.id.column, "setBackgroundResource", if (plates.stub) R.drawable.ticket_stub else 0)
        if (plates.stub) {
            views.setColorStateList(R.id.column, "setBackgroundTintList", ColorStateList.valueOf(event.color))
        }
        // A stub without a time is a plain band
        val side = if (plates.stub && column) STUB_SIDE else 0f
        val ends = if (plates.stub) paddingDp(6f, look.space) else if (column) padding.top else 0f
        views.setViewPadding(R.id.column, px(side), px(ends), px(side), px(ends))
        val width = when {
            !plates.stub -> 42f
            column -> STUB_WIDTH
            else -> BARE_STUB_WIDTH
        }
        views.setInt(R.id.column, "setMinimumWidth", px(width))
        views.setViewLayoutMargin(R.id.column, RemoteViews.MARGIN_END, if (plates.stub) 0f else 12f, DIP)
        if (column) {
            val start = event.column.first()
            views.setTextViewText(R.id.column_start, styled(start, plates.headFont))
            views.setTextViewText(R.id.column_end, styled(event.column.drop(1).joinToString("\n"), plates.textFont))
            textSize(views, R.id.column_start, TITLE_SP)
            textSize(views, R.id.column_end, DETAIL_SP)
            for (id in listOf(R.id.column_start, R.id.column_end)) {
                if (plates.stub) views.setTextColor(id, onColor(event.color)) else views.setColor(id, "setTextColor", detail)
                // A maximum width, so that a last day ("Until …") wraps and leaves the title its room
                views.setInt(id, "setMaxWidth", px(76f * textScale))
            }
        }

        val shown = event.shown
        if (right) {
            // The time or the label stands at the end of the title's first line, or above the title without
            // room; with the time on the right they are never both there. Both places are set, as a row is
            // drawn over an earlier one
            views.show(R.id.time_line, !timeAtRight && (shown.time != null || shown.label != null))
            views.show(R.id.time, !timeAtRight && shown.time != null)
            views.setTextViewText(R.id.time, styled(if (timeAtRight) "" else shown.time.orEmpty(), plates.textFont))
            views.setColor(R.id.time, "setTextColor", detail)
            label(views, R.id.label, if (timeAtRight) null else shown.label, event.today, after = false)
            label(views, R.id.label_below, null, event.today, after = false)
            views.show(R.id.time_right, timeAtRight && shown.time != null)
            views.setTextViewText(R.id.time_right, styled(if (timeAtRight) shown.time.orEmpty() else "", plates.textFont))
            views.setColor(R.id.time_right, "setTextColor", detail)
            label(views, R.id.label_right, if (timeAtRight) shown.label else null, event.today, after = true)
        } else {
            // The column has the time already: the line above the title then only has the label
            val time = shown.time.takeIf { !column }
            // Without room for both on one line, the label goes under the time
            val label = shown.label
            val below = time != null && (!roomy || label != null && !fitBeside(time, label, widthDp))
            views.show(R.id.time_line, time != null || label != null)
            views.show(R.id.time, time != null)
            views.setTextViewText(R.id.time, styled(time.orEmpty(), plates.textFont))
            views.setColor(R.id.time, "setTextColor", detail)
            label(views, R.id.label, label.takeIf { !below }, event.today, after = time != null)
            label(views, R.id.label_below, label.takeIf { below }, event.today, after = false)
            views.show(R.id.time_right, false)
            views.setTextViewText(R.id.time_right, "")
            label(views, R.id.label_right, null, event.today, after = false)
        }
        views.setTextViewText(R.id.title, styled(event.title, plates.titleFont, plates.titleBold))
        views.setColor(R.id.title, "setTextColor", if (event.today) colors.title else colors.titleLater)
        views.show(R.id.location, event.location != null)
        views.setTextViewText(R.id.location, styled(event.location.orEmpty(), plates.textFont))
        views.setColor(R.id.location, "setTextColor", detail)
        textSize(views, R.id.time, DETAIL_SP)
        textSize(views, R.id.time_right, DETAIL_SP)
        textSize(views, R.id.title, TITLE_SP)
        textSize(views, R.id.location, DETAIL_SP)
        val paper = if (plates.stub) (if (size.narrow) 8f else 12f) else 0f
        views.setViewPadding(R.id.texts, px(paper), px(padding.top), px(paper), px(padding.bottom))
    }

    /**
     * Returns whether [time] and [label] fit on one line of a row that is not narrow and has no time column, in
     * a list of [widthDp].
     */
    private fun fitBeside(time: String, label: String, widthDp: Int): Boolean {
        val face = Typeface.create(plates.textFont, Typeface.NORMAL)
        val bar = plates.bar?.let { it.start + it.width + it.gap } ?: 0f
        // 24 dp: the list's padding and the row's. 16 dp: the label's padding, the space before it and some
        // room to spare, as a text view can measure a little wider
        val room = widthDp - 24 - plates.cardPadding.start - plates.cardPadding.end - bar - 16
        val scale = look.eventText / 100f
        return context.textWidthDp(time, DETAIL_SP * scale, 0f, face) +
            context.textWidthDp(label, NOW_LABEL_SP * scale, 0f, face) <= room
    }

    private fun shortTexts(views: RemoteViews, event: PlatedEvent, right: Boolean) {
        val padding = shortPadding
        textSize(views, R.id.time, DETAIL_SP)
        textSize(views, R.id.time_right, DETAIL_SP)
        textSize(views, R.id.title, TITLE_SP)
        val shown = event.shown
        if (right) {
            // The time or the label at the end of the line; on a ticket the stub stays as a plain band.
            // Both places are set, as a row is drawn over an earlier one
            views.show(R.id.time_line, plates.stub)
            views.show(R.id.time, plates.stub)
            views.setTextViewText(R.id.time, styled("", plates.textFont))
            views.setInt(R.id.time, "setBackgroundResource", if (plates.stub) R.drawable.ticket_stub else 0)
            if (plates.stub) {
                views.setColorStateList(R.id.time, "setBackgroundTintList", ColorStateList.valueOf(event.color))
                views.setTextColor(R.id.time, onColor(event.color))
            } else {
                views.setColor(R.id.time, "setTextColor", if (event.today) colors.detail else colors.detailLater)
            }
            views.setViewPadding(R.id.time, 0, px(padding.top), 0, px(padding.bottom))
            views.setInt(R.id.time, "setMinimumWidth", px(if (plates.stub) BARE_STUB_WIDTH else 0f))
            views.setInt(R.id.time_line, "setMinimumWidth", 0)
            label(views, R.id.label, null, event.today, after = false)
            views.show(R.id.time_line_right, true)
            views.show(R.id.time_right, shown.time != null)
            views.setTextViewText(R.id.time_right, styled(shown.time.orEmpty(), plates.textFont))
            views.setInt(R.id.time_right, "setBackgroundResource", 0)
            views.setColor(R.id.time_right, "setTextColor", if (event.today) colors.detail else colors.detailLater)
            views.setViewPadding(R.id.time_right, 0, px(padding.top), 0, px(padding.bottom))
            label(views, R.id.label_right, shown.label, event.today, after = true)
        } else {
            views.show(R.id.time_line, true)
            // On a stub the label is plain text in the stub's colour
            val time = if (plates.stub) listOfNotNull(shown.time, shown.label).joinToString("  ") else shown.time.orEmpty()
            label(views, R.id.label, shown.label.takeIf { !plates.stub }, event.today, after = time.isNotEmpty())
            views.show(R.id.time, plates.stub || time.isNotEmpty())
            views.setTextViewText(R.id.time, styled(time, plates.textFont))
            views.setInt(R.id.time, "setBackgroundResource", if (plates.stub) R.drawable.ticket_stub else 0)
            if (plates.stub) {
                views.setColorStateList(R.id.time, "setBackgroundTintList", ColorStateList.valueOf(event.color))
                views.setTextColor(R.id.time, onColor(event.color))
            } else {
                views.setColor(R.id.time, "setTextColor", if (event.today) colors.detail else colors.detailLater)
            }
            val side = if (plates.stub && time.isNotEmpty()) STUB_SIDE else 0f
            views.setViewPadding(R.id.time, px(side), px(padding.top), px(side), px(padding.bottom))
            val stubWidth = when {
                !plates.stub -> 0f
                time.isNotEmpty() -> STUB_WIDTH
                else -> BARE_STUB_WIDTH
            }
            views.setInt(R.id.time, "setMinimumWidth", px(stubWidth))
            // Without a stub, a width that grows with the text, so that titles line up
            val empty = time.isEmpty() && shown.label == null
            val lineWidth = if (plates.stub || empty) 0f else TIME_WIDTH_SP * textScale
            views.setInt(R.id.time_line, "setMinimumWidth", px(lineWidth))
            views.show(R.id.time_line_right, false)
            views.setTextViewText(R.id.time_right, "")
            label(views, R.id.label_right, null, event.today, after = false)
        }
        views.setTextViewText(R.id.title, styled(event.title, plates.titleFont, plates.titleBold))
        views.setColor(R.id.title, "setTextColor", if (event.today) colors.title else colors.titleLater)
        val paper = if (plates.stub) 12f else 0f
        val start = if (plates.stub) paper else 8f
        views.setViewPadding(R.id.title, px(start), px(padding.top), px(paper), px(padding.bottom))
    }

    /**
     * Puts [label] on its fill in view [id], or hides it. It is a view of its own, because the home screen
     * changes a view's colours with the phone's theme and wallpaper, but not a colour inside a text. [after]
     * says that it follows a text on its line.
     */
    private fun label(views: RemoteViews, id: Int, label: String?, today: Boolean, after: Boolean) {
        views.show(id, label != null)
        if (label == null) return
        views.setTextViewText(id, styled(label, plates.textFont))
        textSize(views, id, NOW_LABEL_SP)
        views.setColor(id, "setTextColor", if (today) colors.nowText else colors.nowTextLater)
        views.setColorStateList(id, "setBackgroundTintList", if (today) colors.nowFill else colors.nowFillLater)
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_START, if (after) 6f else 0f, DIP)
    }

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

    /** Sets an event's text in view [id] to [sp] at 100% of the set size. */
    private fun textSize(views: RemoteViews, id: Int, sp: Float) =
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * look.eventText / 100)

    private fun spaced(padding: Space) = Space(
        padding.start, paddingDp(padding.top, look.space), padding.end, paddingDp(padding.bottom, look.space),
    )

    private fun px(dp: Float): Int = context.px(dp)

    private companion object {
        const val DIP = TypedValue.COMPLEX_UNIT_DIP

        /** A widget narrower than this has less room around the parts of its top bar. */
        const val TIGHT_BAR_BELOW_DP = 260

        /** A ticket's stub in dp: its width with a time and as a plain band, and the room beside the time. */
        const val STUB_WIDTH = 66f
        const val BARE_STUB_WIDTH = 16f
        const val STUB_SIDE = 10f
    }
}
