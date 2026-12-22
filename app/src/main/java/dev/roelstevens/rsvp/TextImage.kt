package dev.roelstevens.rsvp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Returns [text] in Chakra Petch as an image: a home screen does not load an app's own font. Text wider than
 * [maxWidth] pixels wraps. The image has room around the text for the shadow and the halo: 6 dp with a
 * [halo] colour, else 3 dp.
 *
 * An image already in [images] is returned again: the drawings of one update then share it, and Android
 * counts it once. [shadow] is the same for all of them.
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
): Bitmap {
    val metrics = context.resources.displayMetrics
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.chakra_petch)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        letterSpacing = spacing
        this.color = color
    }
    val width = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtMost(maxWidth)
    val key = listOf(text, sizeSp, spacing, color, width, halo)
    images[key]?.let { return it }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setIncludePad(false).build()
    val room = ((if (halo == 0) 3 else 6) * metrics.density).roundToInt()
    val bitmap = Bitmap.createBitmap(width + 2 * room, layout.height + 2 * room, Bitmap.Config.ARGB_8888)
    // So that the image shows one pixel for one pixel
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    canvas.translate(room.toFloat(), room.toFloat())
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
