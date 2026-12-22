package dev.roelstevens.rsvp

// The size of a placed widget, as far as the drawing depends on it. Plain Kotlin, so a unit test can
// run it without a phone.

/**
 * The upright width of a widget. A [low] one has no room for the header with a day heading and an event
 * under it: it has no header, and the list takes all of it.
 */
data class WidgetSize(val widthDp: Int, val low: Boolean)

/** The width of a widget of which the home screen tells no size. */
private const val DEFAULT_WIDTH_DP = 250

/**
 * Returns the size of a widget [widthDp] by [heightDp] with text at [textScale]. Each is 0 when the home
 * screen tells none: then the widget gets the header. The padding stays the same and the header grows
 * little with the text, so the height that a low widget stays under grows by less than the text does.
 */
fun widgetSize(widthDp: Int, heightDp: Int, textScale: Float): WidgetSize = WidgetSize(
    widthDp = widthDp.takeIf { it > 0 } ?: DEFAULT_WIDTH_DP,
    low = heightDp > 0 && heightDp < 155 + 45 * textScale,
)

/** The text scale from which one line shows too little. */
private const val LARGE_TEXT = 1.3f

/** Returns whether [widthDp] is narrower than the first widget gets: the today widget at two columns. */
fun narrow(widthDp: Int): Boolean = widthDp < 220

/**
 * Returns whether the today widget gives each event two lines: when it is narrow or the text is large, one
 * line shows little of a title.
 */
fun twoLines(widthDp: Int, textScale: Float): Boolean = narrow(widthDp) || textScale >= LARGE_TEXT

/** Returns how many lines a location gets at [textScale]: with large text, one line shows little of it. */
fun locationLines(textScale: Float): Int = if (textScale >= LARGE_TEXT) 2 else 1
