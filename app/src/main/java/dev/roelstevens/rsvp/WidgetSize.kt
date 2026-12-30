package dev.roelstevens.rsvp

// The size of a placed widget, as far as the drawing depends on it. Plain Kotlin, so a unit test can
// run it without a phone.

/** The width from which the first widget has its date and label button. */
private const val HEADER_WIDTH_DP = 200

/**
 * Whether the widget shows its refresh button. The widget list's picture (`calendar_widget_preview.xml`)
 * has none, whatever this says.
 */
const val SHOW_REFRESH = false

/**
 * What the top bar holds besides the date and the label button, as `widget_body.xml` draws it: 14 and 6 dp of
 * padding around the date, the 1 dp image after it, and the refresh button's 48 dp with 8 after it. Without
 * the refresh button the label button keeps an 8 dp margin at the end instead.
 */
private const val BESIDE_DATE_DP = 77
private const val BESIDE_DATE_NO_REFRESH_DP = 29

/** A date that is shrunk to less room than this can't be read. */
const val MIN_DATE_ROOM_DP = 48

/**
 * Returns the room for the date in a widget [widthDp] wide with a label button of [labelDp], 0 without one.
 * [besideDp] is what the top bar holds besides the two.
 */
fun dateRoom(
    widthDp: Int,
    labelDp: Int,
    besideDp: Int = if (SHOW_REFRESH) BESIDE_DATE_DP else BESIDE_DATE_NO_REFRESH_DP,
): Int = widthDp - besideDp - labelDp

/** The least height of a row that takes a tap, in dp. */
const val ROW_DP = 44f

/** The height a row needs to be tapped is 44 dp. Android cuts margins down to whole pixels, so keep 1 dp spare. */
private const val TARGET_DP = 45

/** A gap under 1 dp can be cut to no pixel at all, and two cards run into each other. */
private const val MIN_GAP_DP = 1f

/** Returns a style's gap of [base] dp above or below a card at [space] percent. */
fun gapDp(base: Float, space: Int): Float = maxOf(base * space / 100, minOf(base, MIN_GAP_DP))

/** The room above a day heading at 100%, in dp. The same in every style. */
private const val HEAD_ROOM_DP = 16f

/** Returns the room above a day heading at [percent] of [HEAD_ROOM_DP]. */
fun daySpaceDp(percent: Int): Float = HEAD_ROOM_DP * percent / 100

/** Returns a card's room of [base] dp above or below its texts at [space] percent. Half of it always stays. */
fun paddingDp(base: Float, space: Int): Float = base * (100 + space) / 200

/**
 * Returns the minimum height in dp of a card that is [base] dp at 100%, at [space] percent. With [gaps] dp
 * above and below it together, the card and its gaps never get under 45 dp.
 */
fun cardHeightDp(base: Int, space: Int, gaps: Float): Float = maxOf(base - 12 + 12f * space / 100, TARGET_DP - gaps)

/** The width from which the first widget has two lists, each then 300 dp or more. */
private const val TWO_LISTS_WIDTH_DP = 600

/**
 * The upright width of a widget, or one of the sizes a tablet or fold can give it. A [low] one has no room
 * for the header with a day heading and an event under it.
 */
data class WidgetSize(val widthDp: Int, val low: Boolean) {
    /** Whether the first widget has its top bar: else the list takes all of it. */
    val header: Boolean get() = !low && widthDp >= HEADER_WIDTH_DP

    /** Whether the rows get less padding and shorter texts. */
    val narrow: Boolean get() = narrow(widthDp)

    /** Whether the first widget has two lists side by side. */
    val twoLists: Boolean get() = widthDp >= TWO_LISTS_WIDTH_DP
}

/** The width of a widget of which the home screen tells no size. */
const val DEFAULT_WIDTH_DP = 250

/**
 * Returns the size of a widget [widthDp] by [heightDp] with text at [textScale]. Each is 0 when the home
 * screen tells none: then the widget counts as 250 dp wide and not low. The padding stays the same and
 * the header grows little with the text, so the height that a low widget stays under grows by less than the
 * text does.
 */
fun widgetSize(widthDp: Int, heightDp: Int, textScale: Float): WidgetSize = WidgetSize(
    widthDp = widthDp.takeIf { it > 0 } ?: DEFAULT_WIDTH_DP,
    low = heightDp > 0 && heightDp < 155 + 45 * textScale,
)

/**
 * The features of a size that its drawing depends on. Two sizes with the same list draw the same, so one
 * drawing serves both.
 */
private fun drawingKey(size: WidgetSize, todayWidget: Boolean, textScale: Float, time: TimeSetting): List<Boolean> =
    if (todayWidget) {
        // One line per event, and whether its time shows the length, follow the width. The maximum width
        // of a one-line row's time also follows the width, but the narrowest width's value works in all
        listOf(size.narrow, showsLength(!twoLines(size.widthDp, textScale), size.widthDp, textScale, time))
    } else {
        // The time stands at the right of the title's first line only where the list has room for it
        val listWidth = if (size.twoLists) size.widthDp / 2 else size.widthDp
        listOf(size.low, size.header, size.narrow, size.twoLists, time.right && timeOnRight(listWidth, textScale, time.length))
    }

/**
 * Returns whether widgets of these [sizes] can't all take the same drawing, with text at [textScale] and
 * the time set as [time] says.
 */
fun needDrawingEach(sizes: Collection<WidgetSize>, todayWidget: Boolean, textScale: Float, time: TimeSetting): Boolean =
    sizes.map { drawingKey(it, todayWidget, textScale, time) }.distinct().size > 1

/** The text scale from which one line shows too little. */
private const val LARGE_TEXT = 1.3f

/** Returns whether [widthDp] gets narrow rows: two columns on a phone, or three on a narrow one. */
fun narrow(widthDp: Int): Boolean = widthDp < 220

/**
 * Returns whether the today widget gives each event two lines: when it is narrow or the text is large, one
 * line shows little of a title.
 */
fun twoLines(widthDp: Int, textScale: Float): Boolean = narrow(widthDp) || textScale >= LARGE_TEXT

/** Returns whether a style that can puts the time beside the title: it needs the room one line needs. */
fun timeBeside(widthDp: Int, textScale: Float): Boolean = !twoLines(widthDp, textScale)

/** The narrowest list that keeps the time on the right when the length shows too. */
private const val RIGHT_LENGTH_WIDTH_DP = 280

/**
 * Returns whether the time stands at the right of the title's first line in a list [widthDp] wide: not in a
 * narrow list, not from large text, and with the length on only from [RIGHT_LENGTH_WIDTH_DP]. Without room the
 * same text stands above the title instead.
 */
fun timeOnRight(widthDp: Int, textScale: Float, length: Boolean): Boolean =
    !twoLines(widthDp, textScale) && (!length || widthDp >= RIGHT_LENGTH_WIDTH_DP)

/**
 * Returns whether a row shows the length with the time on the right, as [time] says. A full row always has
 * room; a one-line row shows it only where the time at the right has room for it, so that the time stays on
 * one line.
 */
fun showsLength(oneLine: Boolean, widthDp: Int, textScale: Float, time: TimeSetting): Boolean =
    time.right && time.length && (!oneLine || timeOnRight(widthDp, textScale, length = true))

/**
 * Returns the minimum height in dp of a card with the time on the right, with [gaps] dp above and below it
 * together: the row with its gaps is 44 dp, and the whole row takes the event's tap.
 */
fun rightCardHeightDp(gaps: Float): Float = ROW_DP - gaps

/** Returns how many lines a location gets: with large text or in a narrow row, one line shows little of it. */
fun locationLines(textScale: Float, narrow: Boolean): Int = if (narrow || textScale >= LARGE_TEXT) 2 else 1

/** Returns the number of each placed widget, as in its name "Widget #1": one count over both kinds, by ID. */
fun widgetNumbers(ids: Collection<Int>): Map<Int, Int> =
    ids.sorted().withIndex().associate { (index, id) -> id to index + 1 }

/**
 * Returns the most bytes the text images of one update may hold on a screen of [screenWidth] by
 * [screenHeight] pixels: two thirds of Android's limit for a widget's bitmaps, which is 6 x width x height.
 * Android 17 refuses an update over its limit.
 */
fun imageCap(screenWidth: Int, screenHeight: Int): Long = 4L * screenWidth * screenHeight

/** Keeps the images of an update within [cap] bytes: from the first that would not fit, none does. */
class ImageBudget(private val cap: Long) {
    var full = false
        private set

    /** Returns whether the update may hold images of [total] bytes in all. */
    fun take(total: Long): Boolean {
        full = full || total > cap
        return !full
    }
}

/**
 * The most bytes one widget update may hold. From about 0.5 MB one update can make Android drop the home
 * screen as listener, and then the widgets of all apps stop updating; over 1 MB the update call fails. The
 * largest size measured was 333,104 bytes (the test phone, 100 events with the longest texts), so this stays
 * under 0.5 MB with room for one such size. The text images grow with the screen's density, so a denser
 * screen measures more.
 */
const val MAX_UPDATE_BYTES = 400 * 1024

/**
 * Returns whether a size drawn after [keptCount] kept sizes stays in the update, when the whole update
 * then measures [bytesAfter] bytes. The first size always stays, because a widget needs at least one
 * drawing. A later size is dropped once the update would pass [MAX_UPDATE_BYTES]; the next size is then
 * tried against the sizes kept so far.
 */
fun keepSize(keptCount: Int, bytesAfter: Int): Boolean = keptCount == 0 || bytesAfter <= MAX_UPDATE_BYTES

/**
 * Returns the indices of the sizes that stay in one update, in their order, out of [sizeCount] sizes.
 * [measure] returns the bytes the update holds with exactly the sizes at the indices it is given. A size
 * stays while the update with it keeps within [MAX_UPDATE_BYTES], as [keepSize] decides; a size that would
 * pass the limit is dropped, and the next is tried against the sizes kept so far. The first size always stays.
 */
fun keptSizes(sizeCount: Int, measure: (List<Int>) -> Int): List<Int> {
    val kept = mutableListOf<Int>()
    for (index in 0 until sizeCount) {
        if (keepSize(kept.size, measure(kept + index))) kept += index
    }
    return kept
}

/** The most sizes that Android takes in one update. */
private const val MAX_SIZES = 16

/**
 * Returns the size to draw for each of [sizes], by its index, in the order to add them. Sizes that draw the
 * same, as [needDrawingEach] compares them, are all drawn at the narrowest of them. Each still goes in the
 * update under its own size: Android shows the nearest size that fits, which else can be another layout.
 *
 * One size of each layout comes first: the narrowest size, which Android can show on any screen that is tall
 * enough, also after a fold or turn the home screen does not tell RSVP about. Then the current screen's size,
 * the widest that fits [screenWidthDp], then the other layouts from narrow to wide. The rest follow, so that
 * they are dropped first when the update gets too large.
 */
fun pickSizes(
    sizes: List<WidgetSize>,
    screenWidthDp: Int,
    todayWidget: Boolean,
    textScale: Float,
    time: TimeSetting,
): Map<Int, WidgetSize> {
    val byWidth = sizes.indices.sortedBy { sizes[it].widthDp }
    val current = sizes.indices.filter { sizes[it].widthDp <= screenWidthDp }.maxByOrNull { sizes[it].widthDp }
    val order = (listOfNotNull(byWidth.firstOrNull(), current) + byWidth).distinct()
    val layouts = order.groupBy { drawingKey(sizes[it], todayWidget, textScale, time) }.values
    val drawnAt = layouts.flatMap { same ->
        val narrowest = same.map { sizes[it] }.minBy { it.widthDp }
        same.map { it to narrowest }
    }.toMap()
    return (layouts.map { it.first() } + layouts.flatMap { it.drop(1) }).take(MAX_SIZES)
        .associateWith { drawnAt.getValue(it) }
}
