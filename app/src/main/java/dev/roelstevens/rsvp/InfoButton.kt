package dev.roelstevens.rsvp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The (i) beside a title or a short line, shared by the app screen and the settings panel. A tap opens or
 * closes the longer text under it, never in a pop-up, and each (i) moves only its own text. Closed: a 20 dp
 * icon in the soft text colour. Open: the accent colour with a 32 dp ring and a faint fill, the text in a
 * soft box with round corners. Nothing is saved: a screen that is built again starts closed. TalkBack reads
 * "More about {what}" and whether the text is open or closed.
 */
class InfoButton(context: Context, about: String, vararg lines: String) {

    /** The (i) itself, with a 44 dp touch area. Add it right after the title it explains. */
    val button = ImageButton(context)

    /** The longer text in its soft box, GONE until the (i) is opened. Add it under the short line. */
    val box = LinearLayout(context)

    private var open = false

    init {
        button.apply {
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(R.string.more_about, about)
            layoutParams = LinearLayout.LayoutParams(context.dp(44), context.dp(44))
            setOnClickListener { setOpen(!open) }
        }
        box.apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                cornerRadius = context.dp(12).toFloat()
                setColor(withAlpha(context.colour(R.attr.editText), if (context.isDark()) 0x1A else 0x14))
            }
            setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        }
        lines.forEachIndexed { index, line ->
            box.addView(TextView(context).apply {
                text = line
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(context.colour(R.attr.editText))
                setLineSpacing(0f, 1.4f)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                if (index > 0) topMargin = context.dp(8)
            })
        }
        setOpen(false)
    }

    /** Closes the text, as a screen starts and when the (i) itself hides. */
    fun close() = setOpen(false)

    private fun setOpen(now: Boolean) {
        open = now
        box.visibility = if (now) View.VISIBLE else View.GONE
        button.setImageResource(if (now) R.drawable.info_icon_open else R.drawable.info_icon)
        button.imageTintList =
            ColorStateList.valueOf(button.context.colour(if (now) R.attr.editAccent else R.attr.editTextSoft))
        button.background = if (now) {
            // The faint fill inside the ring, under the ripple that shows a press and the keyboard focus
            LayerDrawable(arrayOf(faintFill(button.context), borderlessRipple(button.context))).apply {
                setLayerInset(0, button.context.dp(6), button.context.dp(6), button.context.dp(6), button.context.dp(6))
            }
        } else {
            borderlessRipple(button.context)
        }
        button.stateDescription = button.context.getString(if (now) R.string.info_open else R.string.info_closed)
    }

    /** The faint accent fill of an open (i): stronger on a dark screen, as in the mockup. */
    private fun faintFill(context: Context) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(withAlpha(context.colour(R.attr.editAccent), if (context.isDark()) 0x29 else 0x1A))
    }

    private fun borderlessRipple(context: Context) =
        context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).let {
            val drawable = requireNotNull(it.getDrawable(0))
            it.recycle()
            drawable
        }

    /** Whether the screen's text is light, so its background is dark. */
    private fun Context.isDark(): Boolean {
        val text = colour(R.attr.editText)
        val light = (0.2126 * Color.red(text) + 0.7152 * Color.green(text) + 0.0722 * Color.blue(text)) / 255
        return light > 0.5
    }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)
}
