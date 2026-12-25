package dev.roelstevens.rsvp

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast

private const val ASKED_FIRST = "askedForCalendars"
private const val REQUEST_ON_OPEN = 1
private const val REQUEST_APP_INFO = 3

/**
 * The app screen: name, version, the sentence that RSVP sends nothing from your phone, and the setup as
 * a list of four steps, each with its own state, whatever the others are: allow calendar access, keep
 * it (Android can take it away when the app is not used for months), add a widget, and pick its calendars.
 * At the bottom, the credits: the calendar widget RSVP is based on, with links to its maker's apps. Below
 * the steps, a choice of the app's colours: the phone's own (the start) or the logo's, which also colours
 * every widget's settings panel and their dialogs. What a widget shows is set in its own [EditActivity].
 */
class MainActivity : Activity() {

    private val access = AccessRequest(this)
    private val widgets by lazy { getSystemService(AppWidgetManager::class.java) }

    /** Whether the screen wears the logo's colours, as chosen below the steps. */
    private var logoed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super: the theme sets the screen's colours, and the choice is read once here
        logoed = usesRsvpColours(this)
        setTheme(if (logoed) R.style.Theme_Rsvp_Logoed else R.style.Theme_Rsvp)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        // Not every home screen can add a widget from an app
        findViewById<View>(R.id.widget_buttons).visibility =
            if (widgets.isRequestPinAppWidgetSupported) View.VISIBLE else View.GONE
        mapOf(
            R.id.add_widget to CalendarWidgetProvider::class.java,
            R.id.add_today_widget to TodayWidgetProvider::class.java,
        ).forEach { (button, provider) ->
            findViewById<View>(button).setOnClickListener {
                widgets.requestPinAppWidget(ComponentName(this, provider), null, null)
            }
        }
        findViewById<FlowLayout>(R.id.widget_buttons).gap = px(10f)

        findViewById<View>(R.id.allow_access).setOnClickListener { access.ask() }
        findViewById<View>(R.id.open_app_info).setOnClickListener {
            // Android's docs ask for startActivityForResult here. The result is not used: onResume reads
            // the setting again
            startActivityForResult(appInfoPage(this), REQUEST_APP_INFO)
        }
        mapOf(
            R.id.see_original_widget to "https://play.google.com/store/apps/details?id=com.franco.agenda",
            R.id.see_super_agenda to "https://play.google.com/store/apps/details?id=com.franco.superagenda",
        ).forEach { (button, link) ->
            findViewById<View>(button).setOnClickListener { openLink(link) }
        }
        if (!hasCalendarAccess(this) && !preferences(this).getBoolean(ASKED_FIRST, false)) {
            preferences(this).edit().putBoolean(ASKED_FIRST, true).apply()
            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQUEST_ON_OPEN)
        }
        showColoursChoice()
        if (logoed) styleLogoed()
    }

    override fun onResume() {
        super.onResume()
        showSteps()
        CalendarWidgetProvider.redrawLater(this)
    }

    private fun showSteps() {
        step(
            hasCalendarAccess(this), 1,
            R.string.step_access_todo, R.string.step_access_done,
            R.id.step_access_marker, R.id.step_access_title,
            R.id.step_access_row, R.id.step_access_bar, R.id.step_access_body, R.id.allow_access,
        )
        step(
            packageManager.isAutoRevokeWhitelisted(), 2,
            R.string.step_keep_todo, R.string.step_keep_done,
            R.id.step_keep_marker, R.id.step_keep_title,
            R.id.step_keep_row, R.id.step_keep_bar, R.id.step_keep_body, R.id.open_app_info,
        )
        step(
            CalendarWidgetProvider.placed(this, widgets).isNotEmpty(), 3,
            R.string.step_widget_todo, R.string.step_widget_done,
            R.id.step_widget_marker, R.id.step_widget_title,
            R.id.step_widget_row, R.id.step_widget_bar,
        )
        showCalendarsStep()
    }

    /**
     * Step 4: pick the calendars. Done when every placed widget has a ticked calendar that still exists on
     * the phone. The button opens the settings of the first widget without one, and is hidden without a
     * widget. While the step is to do it carries the instruction; done, the line at the bottom shows again.
     */
    private fun showCalendarsStep() {
        val placed = CalendarWidgetProvider.placed(this, widgets)
        val store = SettingsStore(preferences(this))
        val calendars = if (hasCalendarAccess(this)) readCalendars(this) else null
        val first = placed.firstOrNull { id ->
            val ticked = store.settings(id).calendars
            calendars.orEmpty().none { it.tickedIn(ticked) }
        }
        val done = placed.isNotEmpty() && first == null
        step(
            done, 4,
            R.string.pick_calendars, R.string.step_calendars_done,
            R.id.step_calendars_marker, R.id.step_calendars_title,
            R.id.step_calendars_row, R.id.step_calendars_bar, R.id.step_calendars_body,
        )
        val button = findViewById<View>(R.id.pick_calendars)
        button.visibility = if (first == null) View.GONE else View.VISIBLE
        button.setOnClickListener {
            val id = first ?: return@setOnClickListener
            startActivity(
                Intent(this, EditActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            )
        }
        findViewById<View>(R.id.hold_widget).visibility = if (done) View.VISIBLE else View.GONE
    }

    /**
     * Shows one step. Done: a tick and the done title. To do: its number, the to-do title, and the body
     * and button if it has them. In the logo's look the row also gets its card and bar.
     */
    private fun step(
        done: Boolean, number: Int, todoTitle: Int, doneTitle: Int,
        marker: Int, title: Int, row: Int, bar: Int, vararg onlyToDo: Int,
    ) {
        findViewById<TextView>(marker).text =
            if (done) getString(R.string.ticked) else getString(R.string.step_number, number)
        findViewById<TextView>(title).setText(if (done) doneTitle else todoTitle)
        for (id in onlyToDo) findViewById<View>(id).visibility = if (done) View.GONE else View.VISIBLE
        if (logoed) styleStep(done, row, bar)
    }

    /** Puts a card around a step in the logo's look: an edge and a bar in the step's colour. */
    private fun styleStep(done: Boolean, row: Int, bar: Int) {
        val edge = getColor(if (done) R.color.logo_soft_white else R.color.logo_todo)
        findViewById<View>(row).apply {
            background = GradientDrawable().apply {
                cornerRadius = px(14f).toFloat()
                setStroke(dp(1), edge)
                // White at 4% done and 9% to do, as in the mockup
                setColor(if (done) 0x0AFFFFFF else 0x17FFFFFF)
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        findViewById<View>(bar).apply {
            visibility = View.VISIBLE
            background = GradientDrawable().apply {
                cornerRadius = px(2f).toFloat()
                setColor(edge)
            }
        }
    }

    /**
     * The choice of the app's colours, below the steps: the phone's own (the start) or the logo's. One
     * choice for this screen, every widget's settings panel and their dialogs; a tap applies it at once.
     */
    private fun showColoursChoice() {
        val row = findViewById<LinearLayout>(R.id.colours_choice)
        val names = listOf(getString(R.string.colours_phone), getString(R.string.colours_rsvp))
        val buttons = names.map { RadioButton(this) }
        val accent = themeColour(android.R.attr.colorAccent)
        val soft = themeColour(android.R.attr.textColorSecondary)
        buttons.forEachIndexed { index, button ->
            val name = names[index]
            button.apply {
                buttonDrawable = null
                setBackgroundResource(R.drawable.app_choice)
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(accent, soft),
                    ),
                )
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
                isChecked = (index == 1) == logoed
                setOnClickListener {
                    buttons.forEach { it.isChecked = it === button }
                    setRsvpColours(this@MainActivity, index == 1)
                    recreate()
                }
            }
            row.addView(button)
        }
    }

    /** Gives the screen the logo's look: the icon and the drawn title, the line, and quieter add buttons. */
    private fun styleLogoed() {
        findViewById<LinearLayout>(R.id.app_column).gravity = Gravity.TOP or Gravity.START
        findViewById<View>(R.id.app_icon).visibility = View.VISIBLE
        findViewById<TextView>(R.id.app_title).apply {
            typeface = resources.getFont(R.font.chakra_petch)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setShadowLayer(px(12f).toFloat(), 0f, 0f, 0x99FF7A40.toInt())
        }
        findViewById<TextView>(R.id.app_note).gravity = Gravity.START
        findViewById<View>(R.id.app_rule).visibility = View.VISIBLE
        // The rule's own margins give the room round the line, so the first step needs none
        findViewById<View>(R.id.step_access_row).let {
            (it.layoutParams as LinearLayout.LayoutParams).topMargin = 0
        }
        for (id in listOf(R.id.step_keep_row, R.id.step_widget_row, R.id.step_calendars_row)) {
            findViewById<View>(id).let {
                (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(10)
            }
        }
        for (id in listOf(R.id.add_widget, R.id.add_today_widget)) {
            findViewById<Button>(id).apply {
                setBackgroundResource(R.drawable.button_quiet_logoed)
                setTextColor(getColor(R.color.logo_orange))
            }
        }
    }

    /** Returns the colour of a theme attribute. */
    private fun themeColour(attribute: Int) = obtainStyledAttributes(intArrayOf(attribute)).let {
        val color = it.getColor(0, 0)
        it.recycle()
        color
    }

    private fun dp(value: Int): Int = px(value.toFloat())

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        access.answered(requestCode, grantResults)
    }

    /** Opens [link] in the Play Store or a browser, or says there is no app that can. */
    private fun openLink(link: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (missing: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_LONG).show()
        }
    }
}
