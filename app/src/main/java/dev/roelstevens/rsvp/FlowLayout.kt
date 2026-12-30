package dev.roelstevens.rsvp

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/**
 * Puts its children next to each other, [gap] pixels apart, and on a next line when they do not fit, within
 * its padding. With [lastAtEnd] the last child of a line with more than one stands at the line's end.
 */
class FlowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    var gap = 0
    var lastAtEnd = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inside = width - paddingStart - paddingEnd
        // The whole width: measureChild takes the padding off itself
        children().forEach {
            measureChild(it, MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), heightMeasureSpec)
        }
        setMeasuredDimension(width, paddingTop + place(inside) { _, _, _ -> } + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        place(r - l - paddingStart - paddingEnd) { child, x, y ->
            val start = paddingStart + x
            val left = if (rtl) r - l - start - child.measuredWidth else start
            val top = paddingTop + y
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    private fun children(): List<View> = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != GONE }

    /** Gives each child its place in a line of [width], centred in the line's height, and returns the height of all lines. */
    private fun place(width: Int, at: (View, Int, Int) -> Unit): Int {
        var x = 0
        var y = 0
        var line = 0
        val row = mutableListOf<Pair<View, Int>>()
        fun placeRow() {
            for ((index, placed) in row.withIndex()) {
                val (child, childX) = placed
                val end = lastAtEnd && index > 0 && index == row.lastIndex
                at(child, if (end) width - child.measuredWidth else childX, y + (line - child.measuredHeight) / 2)
            }
            y += line
            row.clear()
            line = 0
            x = 0
        }
        for (child in children()) {
            if (x > 0 && x + child.measuredWidth > width) placeRow()
            row += child to x
            x += child.measuredWidth + gap
            line = maxOf(line, child.measuredHeight)
        }
        placeRow()
        return y
    }
}
