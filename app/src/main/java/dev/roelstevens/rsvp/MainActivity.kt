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

/**
 * The app screen: name, version, a button for each widget that puts it on the home screen, and calendar
 * access. What a widget shows is set in its own [EditActivity].
 */
class MainActivity : Activity() {

    private val access = AccessRequest(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        val widgets = getSystemService(AppWidgetManager::class.java)
        mapOf(
            R.id.add_widget to CalendarWidgetProvider::class.java,
            R.id.add_today_widget to TodayWidgetProvider::class.java,
        ).forEach { (button, provider) ->
            val add = findViewById<View>(button)
            add.visibility = if (widgets.isRequestPinAppWidgetSupported) View.VISIBLE else View.GONE
            add.setOnClickListener { widgets.requestPinAppWidget(ComponentName(this, provider), null, null) }
        }

        findViewById<View>(R.id.allow_access).setOnClickListener { access.ask() }
        if (!hasCalendarAccess(this) && !preferences(this).getBoolean(ASKED_FIRST, false)) {
            preferences(this).edit().putBoolean(ASKED_FIRST, true).apply()
            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQUEST_ON_OPEN)
        }
    }

    override fun onResume() {
        super.onResume()
        val missing = if (hasCalendarAccess(this)) View.GONE else View.VISIBLE
        findViewById<View>(R.id.access_message).visibility = missing
        findViewById<View>(R.id.allow_access).visibility = missing
        CalendarWidgetProvider.redrawLater(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        access.answered(requestCode, grantResults)
    }
}
