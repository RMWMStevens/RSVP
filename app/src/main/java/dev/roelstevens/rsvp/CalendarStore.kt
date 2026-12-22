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
import java.time.Instant
import java.time.ZoneId

// The phone's calendar storage, which RSVP only reads, and what is picked in RSVP

private const val PICKED = "calendars"
private const val STYLE = "style"
private const val BACKGROUND = "background"

/** A calendar on the phone. */
data class PhoneCalendar(val id: Long, val name: String, val account: String, val synced: Boolean)

fun hasCalendarAccess(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

fun pickedCalendars(context: Context): Set<Long> =
    preferences(context).getStringSet(PICKED, null).orEmpty().map { it.toLong() }.toSet()

fun setCalendarPicked(context: Context, id: Long, picked: Boolean) {
    val ids = pickedCalendars(context).let { if (picked) it + id else it - id }
    preferences(context).edit().putStringSet(PICKED, ids.map { it.toString() }.toSet()).apply()
}

/** Returns the picked style and background: Synth with no background until another is picked. */
fun savedLook(context: Context): Look {
    val saved = preferences(context)
    return Look(
        WidgetStyle.entries.firstOrNull { it.name == saved.getString(STYLE, null) } ?: WidgetStyle.SYNTH,
        saved.getInt(BACKGROUND, 0),
    )
}

fun saveLook(context: Context, look: Look) {
    preferences(context).edit().putString(STYLE, look.style.name).putInt(BACKGROUND, look.background).apply()
}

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
    )
    return context.query(Calendars.CONTENT_URI, projection) {
        PhoneCalendar(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty(), synced = it.getInt(3) == 1)
    }?.sortedWith(compareBy<PhoneCalendar, String>(String.CASE_INSENSITIVE_ORDER) { it.account }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

/**
 * Returns the occurrences of all calendars that can belong in the list at [now], or null when the
 * calendar storage does not answer.
 */
fun readEvents(context: Context, now: Long, zone: ZoneId): List<CalendarEvent>? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    // A day of margin on both sides, because all-day events are stored in UTC
    val from = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val to = today.plusDays(DAYS_AHEAD + 2).atStartOfDay(zone).toInstant().toEpochMilli()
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
    )
    return context.query(uri, projection) {
        CalendarEvent(
            id = it.getLong(0),
            calendarId = it.getLong(1),
            calendarName = it.getString(2).orEmpty(),
            title = it.getString(3).orEmpty(),
            color = it.getInt(4),
            begin = it.getLong(5),
            end = it.getLong(6),
            allDay = it.getInt(7) == 1,
            declined = it.getInt(8) == Attendees.ATTENDEE_STATUS_DECLINED,
            // An empty status reads as 0, which means tentative, not cancelled
            cancelled = it.getInt(9) == Events.STATUS_CANCELED,
        )
    }
}

private fun <T> Context.query(uri: Uri, projection: Array<String>, row: (Cursor) -> T): List<T>? =
    contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        buildList { while (cursor.moveToNext()) add(row(cursor)) }
    }
