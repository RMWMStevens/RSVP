package dev.roelstevens.rsvp

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** Puts its children next to each other, [gap] pixels apart, and on a next line when they do not fit. */
class FlowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    var gap = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        children().forEach {
            measureChild(it, MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), heightMeasureSpec)
        }
        setMeasuredDimension(width, place(width) { _, _, _ -> })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        place(r - l) { child, x, y ->
            val left = if (rtl) r - l - x - child.measuredWidth else x
            child.layout(left, y, left + child.measuredWidth, y + child.measuredHeight)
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
            for ((child, childX) in row) at(child, childX, y + (line - child.measuredHeight) / 2)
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
