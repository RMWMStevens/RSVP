package dev.roelstevens.rsvp

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView

private const val ASKED_FIRST = "askedForCalendars"
private const val REQUEST_ON_OPEN = 1
private const val REQUEST_FROM_BUTTON = 2

/**
 * The app screen: name, version, a button that puts the widget on the home screen, and the calendar
 * checklist. The checklist is temporary, until the Settings page takes it over.
 */
class MainActivity : Activity() {

    /** Whether Android wanted a reason shown before the button's request. */
    private var reasonWanted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        val widgets = getSystemService(AppWidgetManager::class.java)
        val addWidget = findViewById<View>(R.id.add_widget)
        addWidget.visibility = if (widgets.isRequestPinAppWidgetSupported) View.VISIBLE else View.GONE
        addWidget.setOnClickListener {
            widgets.requestPinAppWidget(ComponentName(this, CalendarWidgetProvider::class.java), null, null)
        }

        findViewById<View>(R.id.allow_access).setOnClickListener {
            reasonWanted = shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
            askForAccess(REQUEST_FROM_BUTTON)
        }
        if (!hasCalendarAccess(this) && !preferences(this).getBoolean(ASKED_FIRST, false)) {
            preferences(this).edit().putBoolean(ASKED_FIRST, true).apply()
            askForAccess(REQUEST_ON_OPEN)
        }
    }

    override fun onResume() {
        super.onResume()
        showCalendars()
        CalendarWidgetProvider.redrawLater(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        // No reason wanted before and after a refusal: Android no longer shows the question. A question
        // closed without an answer looks the same here, and opening the settings page is fine then too
        val notAskedAnymore = requestCode == REQUEST_FROM_BUTTON &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED &&
            !reasonWanted &&
            !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
        if (notAskedAnymore) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun askForAccess(requestCode: Int) {
        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), requestCode)
    }

    private fun showCalendars() {
        val granted = hasCalendarAccess(this)
        val missing = if (granted) View.GONE else View.VISIBLE
        findViewById<View>(R.id.access_message).visibility = missing
        findViewById<View>(R.id.allow_access).visibility = missing

        val list = findViewById<LinearLayout>(R.id.calendars)
        list.removeAllViews()
        if (!granted) return
        val picked = pickedCalendars(this)
        val rowHeight = (48 * resources.displayMetrics.density).toInt()
        list.addView(heading(getString(R.string.calendars), android.R.style.TextAppearance_DeviceDefault_Medium))
        val all = readCalendars(this)
        if (all == null) {
            list.addView(TextView(this).apply { setText(R.string.cannot_read) })
            return
        }
        all.groupBy { it.account }.forEach { (account, calendars) ->
            list.addView(heading(account, android.R.style.TextAppearance_DeviceDefault_Small))
            for (calendar in calendars) {
                list.addView(
                    CheckBox(this).apply {
                        text = if (calendar.synced) calendar.name else getString(R.string.not_synced, calendar.name)
                        isChecked = calendar.id in picked
                        minHeight = rowHeight
                        setOnCheckedChangeListener { _, checked ->
                            setCalendarPicked(context, calendar.id, checked)
                            CalendarWidgetProvider.redrawLater(context)
                        }
                    },
                )
            }
        }
    }

    private fun heading(title: String, appearance: Int) = TextView(this).apply {
        text = title
        setTextAppearance(appearance)
        isAccessibilityHeading = true
        setPadding(0, (16 * resources.displayMetrics.density).toInt(), 0, 0)
    }
}
