package dev.roelstevens.rsvp

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.KeyEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The dialog that holding a label opens: a field with its [name] and a [note], with Rename, Remove when the
 * label can go ([remove]), and Cancel. [rename] gets the typed text and returns why it can't be the name, or
 * null when it is renamed.
 */
fun Activity.nameDialog(
    title: String,
    name: String,
    note: String,
    rename: (String) -> String?,
    remove: (() -> Unit)?,
): AlertDialog {
    val input = nameField().apply {
        setText(name)
        setSelectAllOnFocus(true)
        // What a screen reader calls the field
        hint = title
    }
    val content = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(8), dp(24), 0)
        addView(input)
        addView(TextView(context).apply {
            text = note
            textSize = 14f
            setTextColor(getColor(R.color.logo_soft_white))
        })
    }
    val builder = AlertDialog.Builder(this)
        .setTitle(title)
        .setView(ScrollView(this).apply { addView(content) })
        .setPositiveButton(R.string.rename, null)
        .setNegativeButton(android.R.string.cancel, null)
    if (remove != null) builder.setNeutralButton(R.string.remove) { _, _ -> remove() }
    val shown = builder.create()
    shown.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    shown.show()

    fun done() {
        val fault = rename(input.text.toString())
        if (fault == null) shown.dismiss() else input.error = fault
    }
    // Set after show(), so that the dialog stays open on a name that can't be used
    shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { done() }
    input.onDone { done() }
    input.requestFocus()
    return shown
}

/** Returns a one-line field to type a label or the name of "all" in. */
fun Context.nameField() = EditText(this).apply {
    // Room past the rule, so that a too long name gets its message instead of being cut
    filters = arrayOf(InputFilter.LengthFilter(MAX_LABEL * 3))
    inputType = InputType.TYPE_CLASS_TEXT
    imeOptions = EditorInfo.IME_ACTION_DONE
    minHeight = dp(48)
}

/** Calls [done] on the keyboard's Done and on Enter. */
fun EditText.onDone(done: () -> Unit) = setOnEditorActionListener { _, _, event ->
    // Enter on a keyboard comes here twice, when pressed and when released
    if (event == null || event.action == KeyEvent.ACTION_DOWN) done()
    true
}
