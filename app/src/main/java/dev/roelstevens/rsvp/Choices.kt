package dev.roelstevens.rsvp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.widget.RadioButton

// The choice buttons both screens build in code, and the colour reader they share. The colours come from
// the theme's edit… attributes, so the phone's look and the logo's look use the same code.

/** Returns the colour of a theme attribute, such as one of the edit… colours. */
fun Context.colour(attribute: Int): Int = obtainStyledAttributes(intArrayOf(attribute)).let {
    val color = it.getColor(0, 0)
    it.recycle()
    color
}

/** Returns the drawable of a theme attribute, such as the ripple behind a button. */
fun Context.selectable(attribute: Int): Drawable = obtainStyledAttributes(intArrayOf(attribute)).let {
    val drawable = requireNotNull(it.getDrawable(0))
    it.recycle()
    drawable
}

/** A colour list that takes [on] in [state] and [off] otherwise. */
fun stateColours(state: Int, on: Int, off: Int) = ColorStateList(
    arrayOf(intArrayOf(state), intArrayOf()),
    intArrayOf(on, off),
)

/** Adds one button per name to [flow], of which [chosen] is checked. A tap checks another and calls [pick]. */
fun Context.addChoices(flow: FlowLayout, names: List<String>, chosen: Int, pick: (Int) -> Unit) {
    val buttons = names.map { RadioButton(this) }
    buttons.forEachIndexed { index, button ->
        val name = names[index]
        button.apply {
            buttonDrawable = null
            setBackgroundResource(R.drawable.edit_choice)
            setTextColor(stateColours(android.R.attr.state_checked, colour(R.attr.editAccent), colour(R.attr.editTextSoft)))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(4), dp(14), dp(4))
            minHeight = dp(48)
            minWidth = dp(64)
            // The tick says without colour which one is chosen. TalkBack reads "checked" instead
            contentDescription = name
            text = name
            setOnCheckedChangeListener { _, checked ->
                text = if (checked) getString(R.string.chosen, name) else name
            }
            isChecked = index == chosen
            setOnClickListener {
                buttons.forEach { it.isChecked = it === button }
                pick(index)
            }
        }
        flow.addView(button)
    }
}
