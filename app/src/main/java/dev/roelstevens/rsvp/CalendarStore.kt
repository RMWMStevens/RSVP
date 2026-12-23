package dev.roelstevens.rsvp

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.ZoneId

// The phone's calendar storage, which RSVP only reads

/** A calendar on the phone. [owned] is one of the person's own, as the storage says. */
data class PhoneCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val synced: Boolean,
    val owned: Boolean = false,
    val color: Int = 0,
)

fun hasCalendarAccess(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

/**
 * Returns every calendar on the phone, also hidden and unsynced ones, by account and name, or null
 * when the calendar storage does not answer.
 */
fun readCalendars(context: Context): List<PhoneCalendar>? {
    val projection = arrayOf(
        Calendars._ID,
        Calendars.CALENDAR_DISPLAY_NAME,
        Calendars.ACCOUNT_NAME,
        Calendars.SYNC_EVENTS,
        Calendars.CALENDAR_ACCESS_LEVEL,
        Calendars.CALENDAR_COLOR,
    )
    return context.query(Calendars.CONTENT_URI, projection) {
        PhoneCalendar(
            it.getLong(0),
            cutText(it.getString(1).orEmpty()),
            it.getString(2).orEmpty(),
            synced = it.getInt(3) == 1,
            owned = it.getInt(4) == Calendars.CAL_ACCESS_OWNER,
            color = it.getInt(5),
        )
    }?.sortedWith(compareBy<PhoneCalendar, String>(String.CASE_INSENSITIVE_ORDER) { it.account }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

/**
 * Returns the occurrences of all calendars that can belong in a list of [days] after today at [now], or null
 * when the calendar storage does not answer.
 */
fun readEvents(context: Context, now: Long, zone: ZoneId, days: Int): List<CalendarEvent>? {
    val today = dayOf(now, zone)
    // A day of margin on both sides, because all-day events are stored in UTC
    val from = midnight(today.minusDays(1), zone)
    val to = midnight(today.plusDays(days + 2L), zone)
    // Not Instances.query(): that leaves out calendars that are hidden in Google Calendar
    val uri = Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, from)
        ContentUris.appendId(it, to)
    }.build()
    val projection = arrayOf(
        Instances.EVENT_ID,
        Instances.CALENDAR_ID,
        Instances.CALENDAR_DISPLAY_NAME,
        Instances.TITLE,
        Instances.DISPLAY_COLOR,
        Instances.BEGIN,
        Instances.END,
        Instances.ALL_DAY,
        Instances.SELF_ATTENDEE_STATUS,
        Instances.STATUS,
        Instances.EVENT_LOCATION,
    )
    return context.query(uri, projection) {
        CalendarEvent(
            id = it.getLong(0),
            calendarId = it.getLong(1),
            calendarName = cutText(it.getString(2).orEmpty()),
            title = cutText(it.getString(3).orEmpty()),
            color = it.getInt(4),
            begin = it.getLong(5),
            end = it.getLong(6),
            allDay = it.getInt(7) == 1,
            declined = it.getInt(8) == Attendees.ATTENDEE_STATUS_DECLINED,
            invited = it.getInt(8) == Attendees.ATTENDEE_STATUS_INVITED,
            // An empty status reads as 0, which means tentative, not cancelled
            cancelled = it.getInt(9) == Events.STATUS_CANCELED,
            location = locationText(it.getString(10))?.let(::cutText),
        )
    }
}

private fun <T> Context.query(uri: Uri, projection: Array<String>, row: (Cursor) -> T): List<T>? =
    contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        buildList { while (cursor.moveToNext()) add(row(cursor)) }
    }
