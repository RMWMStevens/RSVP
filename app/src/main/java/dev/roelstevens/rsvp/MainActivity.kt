package dev.roelstevens.rsvp

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast

private const val ASKED_FIRST = "askedForCalendars"
private const val REQUEST_ON_OPEN = 1
private const val REQUEST_APP_INFO = 3

/**
 * The app screen: name, version, the sentence that RSVP sends nothing from your phone, and the setup as
 * a list of four steps, each with its own state, whatever the others are: allow calendar access, keep
 * it (Android can take it away when the app is not used for months), add a widget, and pick its calendars.
 * At the bottom, the credits: the calendar widget RSVP is based on, with links to its maker's apps. What a
 * widget shows is set in its own [EditActivity].
 */
class MainActivity : Activity() {

    private val access = AccessRequest(this)
    private val widgets by lazy { getSystemService(AppWidgetManager::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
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
            R.id.step_access_marker, R.id.step_access_title, R.id.step_access_body, R.id.allow_access,
        )
        step(
            packageManager.isAutoRevokeWhitelisted(), 2,
            R.string.step_keep_todo, R.string.step_keep_done,
            R.id.step_keep_marker, R.id.step_keep_title, R.id.step_keep_body, R.id.open_app_info,
        )
        step(
            CalendarWidgetProvider.placed(this, widgets).isNotEmpty(), 3,
            R.string.step_widget_todo, R.string.step_widget_done,
            R.id.step_widget_marker, R.id.step_widget_title,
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
        val without = placed.filter { id ->
            calendars == null || calendars.none { it.id in store.settings(id).calendars }
        }
        val done = placed.isNotEmpty() && without.isEmpty()
        step(
            done, 4,
            R.string.pick_calendars, R.string.step_calendars_done,
            R.id.step_calendars_marker, R.id.step_calendars_title, R.id.step_calendars_body, R.id.pick_calendars,
        )
        val button = findViewById<View>(R.id.pick_calendars)
        button.visibility = if (!done && placed.isNotEmpty()) View.VISIBLE else View.GONE
        button.setOnClickListener {
            val id = without.firstOrNull() ?: placed.firstOrNull() ?: return@setOnClickListener
            startActivity(
                Intent(this, EditActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            )
        }
        findViewById<View>(R.id.hold_widget).visibility = if (done) View.VISIBLE else View.GONE
    }

    /**
     * Shows one step. Done: a tick and the done title. To do: its number, the to-do title, and the body
     * and button if it has them.
     */
    private fun step(
        done: Boolean, number: Int, todoTitle: Int, doneTitle: Int,
        marker: Int, title: Int, vararg onlyToDo: Int,
    ) {
        findViewById<TextView>(marker).text =
            if (done) getString(R.string.ticked) else getString(R.string.step_number, number)
        findViewById<TextView>(title).setText(if (done) doneTitle else todoTitle)
        for (id in onlyToDo) findViewById<View>(id).visibility = if (done) View.GONE else View.VISIBLE
    }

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
