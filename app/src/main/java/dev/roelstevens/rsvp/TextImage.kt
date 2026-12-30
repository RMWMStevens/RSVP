package dev.roelstevens.rsvp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How an event's text lays out in its image, as its text view would. The defaults: any number of lines, no hyphen. */
data class TextLines(
    /** The most lines, the last one ending in "…" when the text is longer. */
    val maxLines: Int = Int.MAX_VALUE,
    /** A word too long for its line breaks with a hyphen. */
    val hyphen: Boolean = false,
    /** The least width of the text in pixels, so that titles line up after a time. */
    val minWidth: Int = 0,
    /** Where the first line's baseline must be at least, in pixels from the top of the text, so that it lines up. */
    val baseline: Int = 0,
)

// Kept: an update asks for it for each of its texts, and looking it up each time showed in a profile
private var chakra: Typeface? = null

/** Returns the font Chakra Petch. */
fun chakraFont(context: Context): Typeface =
    chakra ?: context.resources.getFont(R.font.chakra_petch).also { chakra = it }

/** Returns the paint of a text in Chakra Petch at [size] in [unit]. */
private fun chakraPaint(context: Context, size: Float, unit: Int, spacing: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = chakraFont(context)
    textSize = TypedValue.applyDimension(unit, size, context.resources.displayMetrics)
    letterSpacing = spacing
}

/** Returns where the baseline of one line in Chakra Petch at [sizeSp] is, in pixels from the top of its text. */
fun chakraBaseline(context: Context, sizeSp: Float): Int =
    -chakraPaint(context, sizeSp, TypedValue.COMPLEX_UNIT_SP, 0f).fontMetricsInt.ascent

/**
 * Returns [text] in Chakra Petch as an image: a home screen does not load an app's own font. Text wider than
 * [maxWidth] pixels wraps, as [lines] says. The image has room around the text for the shadow and the halo:
 * 6 dp with a [halo] colour, else 3 dp. With a [gradient] the text's colours run from the top of its letters
 * to their foot, instead of [color]. [text] can hold the spans of a filled label. A letter that the font
 * lacks shows in the phone's font.
 *
 * An image already in [images] is returned again: the drawings of one update then share it, and Android
 * counts it once.
 */
fun textImage(
    context: Context,
    images: MutableMap<Any, Bitmap>,
    text: CharSequence,
    sizeSp: Float,
    spacing: Float,
    color: Int,
    maxWidth: Int,
    shadow: Boolean,
    halo: Int = 0,
    gradient: IntArray? = null,
    lines: TextLines = TextLines(),
    unit: Int = TypedValue.COMPLEX_UNIT_SP,
): Bitmap {
    val metrics = context.resources.displayMetrics
    val paint = chakraPaint(context, sizeSp, unit, spacing).apply { this.color = color }
    val limit = maxWidth.coerceAtLeast(1)
    val width = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(lines.minWidth).coerceIn(1, limit)
    // A text's spans are not part of what it equals, so their places are in the key
    val spans = (text as? Spanned)?.let { spanned ->
        spanned.getSpans(0, spanned.length, Any::class.java)
            .map { Triple(it.javaClass, spanned.getSpanStart(it), spanned.getSpanEnd(it)) }
    }
    val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val key = listOf(text.toString(), spans, sizeSp, unit, spacing, color, width, shadow, halo, gradient?.toList(), lines, rtl)
    images[key]?.let { return it }
    // As a text view aligns at its start: the side of the screen's direction, also for a text of the other one
    val textDirection = if (rtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR
    val alignment = if (textDirection.isRtl(text, 0, text.length) == rtl) {
        Layout.Alignment.ALIGN_NORMAL
    } else {
        Layout.Alignment.ALIGN_OPPOSITE
    }
    val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setIncludePad(false)
        // As a text view: a line with letters of the phone's font gets the height that they need
        .setUseLineSpacingFromFallbacks(true)
        .setTextDirection(textDirection)
        .setAlignment(alignment)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(
            if (lines.hyphen) Layout.HYPHENATION_FREQUENCY_NORMAL else Layout.HYPHENATION_FREQUENCY_NONE,
        )
    if (lines.maxLines < Int.MAX_VALUE) builder.setMaxLines(lines.maxLines).setEllipsize(TextUtils.TruncateAt.END)
    val layout = builder.build()
    val room = ((if (halo == 0) 3 else 6) * metrics.density).roundToInt()
    val drop = (lines.baseline - layout.getLineBaseline(0)).coerceAtLeast(0)
    val bitmap = Bitmap.createBitmap(width + 2 * room, layout.height + drop + 2 * room, Bitmap.Config.ARGB_8888)
    // So that the image shows one pixel for one pixel
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    canvas.translate(room.toFloat(), (room + drop).toFloat())
    if (gradient != null) {
        // From the top of the letters to their foot
        val height = layout.height.toFloat()
        paint.shader = LinearGradient(0f, height * 0.15f, 0f, height * 0.88f, gradient, null, Shader.TileMode.CLAMP)
    }
    if (halo != 0) {
        paint.setShadowLayer(6 * metrics.density, 0f, 0f, halo)
        layout.draw(canvas)
    }
    if (shadow) {
        paint.setShadowLayer(2 * metrics.density, 0f, metrics.density, 0xD9000000.toInt())
    } else {
        paint.clearShadowLayer()
    }
    layout.draw(canvas)
    // RemoteViews copies an image that can still change into shared memory: for a list's row once for the list
    // and once more for the widget. A shared image is that copy already, so it is made once, here
    val shared = bitmap.asShared()
    // The copy does not keep it
    shared.density = metrics.densityDpi
    bitmap.recycle()
    images[key] = shared
    return shared
}

/** What a flap of the date has around its word, and between two flaps, in dp. */
private const val FLAP_SIDE = 9
private const val FLAP_ENDS = 3
private const val FLAP_GAP = 4

// A tight top bar has narrower flaps, so that its letters stay readable
private const val TIGHT_FLAP_SIDE = 4
private const val TIGHT_FLAP_GAP = 2

private fun flapPaint(context: Context, sizeSp: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
    letterSpacing = 0.03f
}

/** Returns the width in dp of [words] as the flaps of [flapImage]. */
fun flapWidthDp(context: Context, words: List<String>, sizeSp: Float, tight: Boolean): Int {
    val paint = flapPaint(context, sizeSp)
    val text = words.sumOf { paint.measureText(it).toDouble() } / context.resources.displayMetrics.density
    val side = if (tight) TIGHT_FLAP_SIDE else FLAP_SIDE
    val gap = if (tight) TIGHT_FLAP_GAP else FLAP_GAP
    return ceil(text).toInt() + words.size * (2 * side) + (words.size - 1) * gap
}

/** Returns [words] as an image of a departures board: a flap per word, with the line where it turns. */
fun flapImage(
    context: Context,
    images: MutableMap<Any, Bitmap>,
    words: List<String>,
    sizeSp: Float,
    color: Int,
    flap: Int,
    tight: Boolean,
): Bitmap {
    val key = listOf(words, sizeSp, color, flap, tight)
    images[key]?.let { return it }
    val metrics = context.resources.displayMetrics
    val dp = metrics.density
    val paint = flapPaint(context, sizeSp)
    val font = paint.fontMetrics
    val height = ceil(font.descent - font.ascent + 2 * FLAP_ENDS * dp).toInt()
    val side = (if (tight) TIGHT_FLAP_SIDE else FLAP_SIDE) * dp
    val gap = (if (tight) TIGHT_FLAP_GAP else FLAP_GAP) * dp
    val widths = words.map { paint.measureText(it) + 2 * side }
    val width = ceil(widths.sum() + (words.size - 1) * gap).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    val fold = Paint().apply { this.color = 0xCC000000.toInt() }
    var start = 0f
    words.forEachIndexed { index, word ->
        val box = RectF(start, 0f, start + widths[index], height.toFloat())
        paint.color = flap
        canvas.drawRoundRect(box, 5 * dp, 5 * dp, paint)
        paint.color = color
        canvas.drawText(word, start + side, FLAP_ENDS * dp - font.ascent, paint)
        canvas.drawRect(box.left, height / 2f, box.right, height / 2f + dp, fold)
        start = box.right + gap
    }
    // Shared as in textImage: a copy of a drawing then holds this same image, not a second one
    val shared = bitmap.asShared()
    shared.density = metrics.densityDpi
    bitmap.recycle()
    images[key] = shared
    return shared
}
