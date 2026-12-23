package dev.roelstevens.rsvp

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.view.View
import android.widget.TextView

private const val ASKED_FIRST = "askedForCalendars"
private const val REQUEST_ON_OPEN = 1
private const val REQUEST_APP_INFO = 3

/**
 * The app screen: name, version, and the setup as a list of three steps, each with its own state, whatever
 * the others are: allow calendar access, keep it (Android can take it away when the app is not opened for
 * months), and add a widget. What a widget shows is set in its own [EditActivity].
 */
class MainActivity : Activity() {

    private val access = AccessRequest(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        // The marker column grows with the text size, as in the design
        val markerWidth = (32 * resources.configuration.fontScale * resources.displayMetrics.density).toInt()
        for (id in listOf(R.id.step_access_marker, R.id.step_keep_marker, R.id.step_widget_marker)) {
            findViewById<View>(id).layoutParams.width = markerWidth
        }

        val widgets = getSystemService(AppWidgetManager::class.java)
        // A home screen that cannot add a widget from an app gets no buttons, as before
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
        findViewById<FlowLayout>(R.id.widget_buttons).gap = (10 * resources.displayMetrics.density).toInt()

        findViewById<View>(R.id.allow_access).setOnClickListener { access.ask() }
        findViewById<View>(R.id.open_app_info).setOnClickListener {
            // The result is not used: onResume reads the setting again
            startActivityForResult(appInfoPage(this), REQUEST_APP_INFO)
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

    /** Each step shows its own state, whatever the others are. */
    private fun showSteps() {
        val widgets = getSystemService(AppWidgetManager::class.java)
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
            R.id.step_widget_marker, R.id.step_widget_title, null, null,
        )
    }

    /**
     * One step of the setup. Done: a tick and the done title, without the body and the button. To do: the
     * step's number, the to-do title, the body and the button.
     */
    private fun step(
        done: Boolean, number: Int, todoTitle: Int, doneTitle: Int,
        marker: Int, title: Int, body: Int?, button: Int?,
    ) {
        findViewById<TextView>(marker).text =
            if (done) getString(R.string.ticked) else getString(R.string.step_number, number)
        findViewById<TextView>(title).setText(if (done) doneTitle else todoTitle)
        body?.let { findViewById<View>(it).visibility = if (done) View.GONE else View.VISIBLE }
        button?.let { findViewById<View>(it).visibility = if (done) View.GONE else View.VISIBLE }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        access.answered(requestCode, grantResults)
    }
}
