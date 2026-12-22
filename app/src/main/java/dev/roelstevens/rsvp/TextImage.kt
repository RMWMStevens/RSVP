package dev.roelstevens.rsvp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Returns [text] in Chakra Petch as an image: a home screen does not load an app's own font. Text wider than
 * [maxWidth] pixels wraps. The image has room around the text for the shadow and the halo: 6 dp with a
 * [halo] colour, else 3 dp. With a [gradient] the text's colours run from the top of its letters to their
 * foot, instead of [color].
 *
 * An image already in [images] is returned again: the drawings of one update then share it, and Android
 * counts it once.
 */
fun textImage(
    context: Context,
    images: MutableMap<Any, Bitmap>,
    text: String,
    sizeSp: Float,
    spacing: Float,
    color: Int,
    maxWidth: Int,
    shadow: Boolean,
    halo: Int = 0,
    gradient: IntArray? = null,
): Bitmap {
    val metrics = context.resources.displayMetrics
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.chakra_petch)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        letterSpacing = spacing
        this.color = color
    }
    val width = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtMost(maxWidth)
    val key = listOf(text, sizeSp, spacing, color, width, shadow, halo, gradient?.toList())
    images[key]?.let { return it }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setIncludePad(false).build()
    val room = ((if (halo == 0) 3 else 6) * metrics.density).roundToInt()
    val bitmap = Bitmap.createBitmap(width + 2 * room, layout.height + 2 * room, Bitmap.Config.ARGB_8888)
    // So that the image shows one pixel for one pixel
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    canvas.translate(room.toFloat(), room.toFloat())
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
    images[key] = bitmap
    return bitmap
}

/** What a flap of the date has around its word, and between two flaps, in dp. */
private const val FLAP_SIDE = 9
private const val FLAP_ENDS = 3
private const val FLAP_GAP = 4

// A narrow top bar has narrower flaps, so that its letters stay readable
private const val NARROW_FLAP_SIDE = 4
private const val NARROW_FLAP_GAP = 2

private fun flapPaint(context: Context, sizeSp: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
    letterSpacing = 0.03f
}

/** Returns the width in dp of [words] as the flaps of [flapImage]. */
fun flapWidthDp(context: Context, words: List<String>, sizeSp: Float, narrow: Boolean): Int {
    val paint = flapPaint(context, sizeSp)
    val text = words.sumOf { paint.measureText(it).toDouble() } / context.resources.displayMetrics.density
    val side = if (narrow) NARROW_FLAP_SIDE else FLAP_SIDE
    val gap = if (narrow) NARROW_FLAP_GAP else FLAP_GAP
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
    narrow: Boolean,
): Bitmap {
    val key = listOf(words, sizeSp, color, flap, narrow)
    images[key]?.let { return it }
    val metrics = context.resources.displayMetrics
    val dp = metrics.density
    val paint = flapPaint(context, sizeSp)
    val font = paint.fontMetrics
    val height = ceil(font.descent - font.ascent + 2 * FLAP_ENDS * dp).toInt()
    val side = (if (narrow) NARROW_FLAP_SIDE else FLAP_SIDE) * dp
    val gap = (if (narrow) NARROW_FLAP_GAP else FLAP_GAP) * dp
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
    images[key] = bitmap
    return bitmap
}
