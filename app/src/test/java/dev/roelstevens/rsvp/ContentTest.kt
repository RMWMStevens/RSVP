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
        loadedContent(data, settings, labels, noon, zone, LabelNames())

    private fun LoadedContent.ids() =
        (content as WidgetContent.Events).agenda.sections.flatMap { it.events }.map { it.event.id }

    @Test
    fun loadedContent_calendarWithSeveralLabels_showsUnderEachAndNeverTwice() {
        assertEquals(listOf(1L, 2L), loaded().ids())
        assertEquals(listOf(1L, 2L), loaded(settings.copy(show = "me")).ids())
        assertEquals(listOf(2L), loaded(settings.copy(show = "work")).ids())
    }

    @Test
    fun loadedContent_tickOnACopy_listsTheSharedCalendarOnce() {
        val shared = listOf(PhoneCalendar(1, "Shared", "account", synced = true, ids = setOf(1L, 2L)))
        // The storage has the event under both rows
        val both = CalendarData(true, shared, listOf(event(1, 1), event(2, 2)))

        assertEquals(listOf(1L), loaded(WidgetSettings(calendars = setOf(2)), both).ids())
        assertEquals(listOf(1L), loaded(WidgetSettings(calendars = setOf(1, 2)), both).ids())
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
    fun loadedContent_cannotRead_looksAgainSoonNotOnlyAtMidnight() {
        // At noon the retry comes long before midnight
        assertEquals(noon + RETRY_MILLIS, loaded(data = CalendarData(true, null, null)).nextChange)
        // Late in the evening midnight comes first
        val late = at("2026-12-22T23:50")
        val result = loadedContent(CalendarData(true, null, null), settings, labels, late, zone, LabelNames())
        assertEquals(at("2026-12-23T00:00"), result.nextChange)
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

    @Test
    fun loadedContent_labelOfAnUntickedCalendarOnly_saysNoEventsForIt() {
        // Only calendar 2 has the label "work", and it is not ticked
        val result = loaded(WidgetSettings(calendars = setOf(1), show = "work"))

        assertEquals(WidgetContent.Message(Reason.NO_EVENTS, 14, "work"), result.content)
    }

    @Test
    fun loadWidget_labelOfAnUntickedCalendarOnly_staysOn() {
        val store = SettingsStore(FakePreferences())
        store.setLabels(1, 2, setOf("me", "work"))
        store.save(1, WidgetSettings(calendars = setOf(1), show = "work"))

        val (widget, _) = loadWidget(store, data, 1, noon, zone)

        assertEquals("work", widget.filter.shown)
        assertEquals("work", store.settings(1).show)
    }

    @Test
    fun loadedContent_endedAllDayAndInvitesSettings_eachFilterItsOwnEvents() {
        val ended = event(3, 1).copy(begin = at("2026-12-22T09:00"), end = at("2026-12-22T10:00"))
        val allDay = event(4, 1).copy(
            begin = at("2026-12-22T01:00"), end = at("2026-12-23T01:00"), allDay = true,
        )
        val invited = event(5, 1).copy(invited = true)
        val mixed = CalendarData(true, calendars, listOf(ended, allDay, invited))
        fun shown(ended: Boolean, allDay: Boolean, invites: Boolean) =
            loaded(settings.copy(ended = ended, allDay = allDay, invites = invites), mixed).ids().sorted()

        assertEquals(listOf(3L, 4L, 5L), shown(ended = true, allDay = true, invites = true))
        assertEquals(listOf(4L, 5L), shown(ended = false, allDay = true, invites = true))
        assertEquals(listOf(3L, 5L), shown(ended = true, allDay = false, invites = true))
        assertEquals(listOf(3L, 4L), shown(ended = true, allDay = true, invites = false))
    }

    @Test
    fun loadedContent_chooseWithoutTimeLeft_hasNoMinutesLeft() {
        val on = event(3, 1).copy(begin = at("2026-12-22T11:00"), end = at("2026-12-22T13:00"))
        fun minutes(time: TimeSetting) =
            (loaded(settings.copy(time = time), CalendarData(true, calendars, listOf(on))).content as WidgetContent.Events)
                .agenda.sections.single().events.single().minutesLeft

        assertNull(minutes(TimeSetting(automatic = false, left = false)))
        assertEquals(60, minutes(TimeSetting(automatic = true, left = false)))
    }

    @Test
    fun loadedContent_timeOnTheRight_followsOnlyTheTimeLeftSwitch() {
        val on = event(3, 1).copy(begin = at("2026-12-22T11:00"), end = at("2026-12-22T13:00"))
        val data = CalendarData(true, calendars, listOf(on))
        fun minutes(time: TimeSetting) =
            (loaded(settings.copy(time = time), data).content as WidgetContent.Events)
                .agenda.sections.single().events.single().minutesLeft

        assertEquals(60, minutes(TimeSetting(right = true, left = true)))
        assertNull(minutes(TimeSetting(right = true, left = false)))
        // Automatic does not turn the time left on with the time on the right
        assertNull(minutes(TimeSetting(automatic = true, right = true, left = false)))
    }
}
