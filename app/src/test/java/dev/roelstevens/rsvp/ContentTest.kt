package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ContentTest {

    private val zone = ZoneId.of("Europe/Amsterdam")

    private fun at(time: String): Long = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()

    private val noon = at("2026-12-22T12:00")
    private val calendars = listOf(
        PhoneCalendar(1, "Own", "account", synced = true, owned = true),
        PhoneCalendar(2, "Work", "account", synced = true),
    )
    private val labels = mapOf(2L to setOf("me", "work"))

    private fun event(id: Long, calendar: Long) = CalendarEvent(
        id, calendar, "Calendar", "Event $id", 0, at("2026-12-22T14:00"), at("2026-12-22T15:00"), allDay = false,
    )

    private val data = CalendarData(true, calendars, listOf(event(1, 1), event(2, 2)))
    private val settings = WidgetSettings(calendars = setOf(1, 2))

    private fun loaded(settings: WidgetSettings = this.settings, data: CalendarData = this.data) =
        loadedContent(data, settings, labels, noon, zone)

    private fun LoadedContent.ids() =
        (content as WidgetContent.Events).agenda.sections.flatMap { it.events }.map { it.event.id }

    @Test
    fun loadedContent_calendarWithSeveralLabels_showsUnderEachAndNeverTwice() {
        assertEquals(listOf(1L, 2L), loaded().ids())
        assertEquals(listOf(1L, 2L), loaded(settings.copy(show = "me")).ids())
        assertEquals(listOf(2L), loaded(settings.copy(show = "work")).ids())
    }

    @Test
    fun loadedContent_nothingUnderALabel_namesTheLabelAndTheDays() {
        val result = loaded(settings.copy(days = 7, show = "work"), CalendarData(true, calendars, emptyList()))

        assertEquals(WidgetContent.Message(Reason.NO_EVENTS, 7, "work"), result.content)
    }

    @Test
    fun loadedContent_noAccessNothingTickedOrNoStorage_saysWhy() {
        fun reason(data: CalendarData, settings: WidgetSettings = this.settings) =
            (loaded(settings, data).content as WidgetContent.Message).reason

        assertEquals(Reason.NEEDS_ACCESS, reason(CalendarData(false, null, null)))
        assertEquals(Reason.PICK_CALENDARS, reason(data, WidgetSettings()))
        assertEquals(Reason.CANNOT_READ, reason(CalendarData(true, null, null)))
        // The ticked calendars are gone from the phone
        assertEquals(Reason.PICK_CALENDARS, reason(data, WidgetSettings(calendars = setOf(7))))
    }

    @Test
    fun loadWidget_labelNoCalendarHasAnymore_goesBackToAll() {
        val store = SettingsStore(FakePreferences())
        store.save(1, settings.copy(show = "club"))

        val (widget, _) = loadWidget(store, data, 1, noon, zone)

        assertNull(widget.filter.shown)
        assertNull(store.settings(1).show)
    }

    @Test
    fun loadWidget_storageNotAnswering_keepsTheLabel() {
        val store = SettingsStore(FakePreferences())
        store.save(1, settings.copy(show = "work"))

        loadWidget(store, CalendarData(true, null, null), 1, noon, zone)

        assertEquals("work", store.settings(1).show)
    }
}
