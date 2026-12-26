package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class AgendaTest {

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.parse("2026-12-22")
    private val noon = at("2026-12-22T12:00")
    private var nextId = 0L

    private fun at(time: String): Long = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()

    private fun timed(title: String, begin: String, end: String, calendar: Long = 1) =
        CalendarEvent(++nextId, calendar, "Calendar $calendar", title, 0, at(begin), at(end), allDay = false)

    /** An all-day event from [first] to [last], stored in UTC with an exclusive end. */
    private fun allDay(title: String, first: String, last: String = first): CalendarEvent {
        fun utc(day: LocalDate) = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return CalendarEvent(
            ++nextId, 1, "Calendar 1", title, 0,
            utc(LocalDate.parse(first)), utc(LocalDate.parse(last).plusDays(1)), allDay = true,
        )
    }

    private fun build(vararg events: CalendarEvent, now: Long = noon) = agenda(events.toList(), setOf(1), now, zone)

    private fun Agenda.titles() = sections.map { section -> section.events.map { it.event.title } }

    @Test
    fun agenda_severalDays_groupsByDayWithAllDayFirstThenStartThenTitle() {
        val result = build(
            timed("Later", "2026-12-24T09:00", "2026-12-24T10:00"),
            timed("b", "2026-12-22T14:00", "2026-12-22T15:00"),
            timed("A", "2026-12-22T14:00", "2026-12-22T16:00"),
            timed("Early", "2026-12-22T13:00", "2026-12-22T13:30"),
            allDay("Holiday", "2026-12-22"),
        )

        assertEquals(listOf(listOf("Holiday", "Early", "A", "b"), listOf("Later")), result.titles())
        assertEquals(listOf(today, today.plusDays(2)), result.sections.map { it.firstDay })
    }

    @Test
    fun agenda_afterTwoWeeks_isLeftOut() {
        val result = build(
            timed("Last day", "2027-01-05T23:00", "2027-01-05T23:30"),
            timed("Too late", "2027-01-06T00:00", "2027-01-06T01:00"),
        )

        assertEquals(listOf(listOf("Last day")), result.titles())
    }

    @Test
    fun agenda_moreThanHundredEvents_keepsTheFirstHundred() {
        val events = (100 downTo 0).map { timed("%03d".format(it), "2026-12-23T09:00", "2026-12-23T10:00") }

        val result = build(*events.toTypedArray())

        assertEquals(100, result.sections.single().events.size)
        assertEquals("099", result.sections.single().events.last().event.title)
    }

    @Test
    fun agenda_multiDayOnNow_isPinnedAboveTodayUnderItsRange() {
        val result = build(
            allDay("Today", "2026-12-22"),
            allDay("Trip", "2026-12-20", "2026-12-24"),
            timed("Also trip", "2026-12-20T17:00", "2026-12-24T14:00"),
            timed("Older", "2026-11-23T09:00", "2026-12-23T10:00"),
        )

        assertEquals(listOf(listOf("Older"), listOf("Trip", "Also trip"), listOf("Today")), result.titles())
        assertEquals(listOf(true, true, false), result.sections.map { it.pinned })
        assertEquals(LocalDate.parse("2026-12-24"), result.sections[1].lastDay)
    }

    @Test
    fun agenda_multiDayLaterToday_isPinnedFromTheStartOfTheDay() {
        val result = build(timed("Stars", "2026-12-22T23:00", "2026-12-23T01:00"))

        assertTrue(result.sections.single().pinned)
        assertEquals(false, result.sections.single().events.single().onNow)
    }

    @Test
    fun agenda_multiDayNotStarted_standsUnderItsFirstDayWithItsLastDay() {
        val section = build(timed("Stars", "2026-12-23T23:00", "2026-12-24T01:00")).sections.single()

        assertEquals(false, section.pinned)
        assertEquals(today.plusDays(1), section.firstDay)
        assertEquals(today.plusDays(1), section.lastDay)
        assertEquals(today.plusDays(2), section.events.single().until)
    }

    @Test
    fun agenda_endAtMidnight_doesNotCountForTheNextDay() {
        val section = build(timed("Film", "2026-12-23T22:00", "2026-12-24T00:00")).sections.single()

        assertNull(section.events.single().until)
    }

    @Test
    fun agenda_springClockChange_keepsDaysAndTimes() {
        val now = at("2027-03-27T12:00")
        val result = build(
            timed("Night", "2027-03-27T23:00", "2027-03-28T03:30"),
            allDay("Sunday", "2027-03-28"),
            now = now,
        )

        assertEquals(listOf(listOf("Night"), listOf("Sunday")), result.titles())
        assertNull(result.sections[1].events.single().until)
        assertEquals(at("2027-03-27T23:00"), result.nextChange)

        val sunday = build(allDay("Sunday", "2027-03-28"), now = at("2027-03-28T12:00"))
        // The day has 23 hours: the event still ends at the next midnight
        assertEquals(at("2027-03-29T00:00"), sunday.nextChange)
    }

    @Test
    fun agenda_autumnClockChange_keepsAllDayEventToMidnight() {
        val event = allDay("Sunday", "2026-10-25")

        val late = build(event, now = at("2026-10-25T23:59"))
        val after = build(event, now = at("2026-10-26T00:00"))

        assertEquals(listOf(listOf("Sunday")), late.titles())
        assertEquals(at("2026-10-26T00:00"), late.nextChange)
        assertTrue(after.sections.isEmpty())
    }

    @Test
    fun agenda_endedEvent_leavesAtItsEnd() {
        val event = timed("Call", "2026-12-22T11:00", "2026-12-22T12:00")

        assertEquals(listOf(listOf("Call")), build(event, now = noon - 1).titles())
        assertTrue(build(event, now = noon).sections.isEmpty())
    }

    @Test
    fun agenda_allDayEvent_leavesAtMidnightAfterItsLastDay() {
        val event = allDay("Trip", "2026-12-20", "2026-12-22")

        assertEquals(listOf(listOf("Trip")), build(event, now = at("2026-12-22T23:59")).titles())
        assertTrue(build(event, now = at("2026-12-23T00:00")).sections.isEmpty())
    }

    @Test
    fun agenda_runningEvent_isOnNow() {
        val events = build(
            timed("Running", "2026-12-22T12:00", "2026-12-22T13:00"),
            timed("Next", "2026-12-22T12:01", "2026-12-22T13:00"),
        ).sections.single().events

        assertEquals(listOf(true, false), events.map { it.onNow })
    }

    @Test
    fun agenda_midnight_movesTheDaysUp() {
        val event = timed("Breakfast", "2026-12-23T08:00", "2026-12-23T09:00")

        val after = build(event, now = at("2026-12-23T00:00"))

        assertEquals(at("2026-12-23T00:00"), build(event).nextChange)
        assertEquals(after.today, after.sections.single().firstDay)
    }

    @Test
    fun agenda_nextChange_isTheNextStartWhileNothingIsOn() {
        val first = timed("First", "2026-12-22T14:00", "2026-12-22T15:00")
        val second = timed("Second", "2026-12-22T16:00", "2026-12-22T17:00")

        assertEquals(at("2026-12-22T14:00"), build(first, second).nextChange)
        assertEquals(at("2026-12-22T16:00"), build(first, second, now = at("2026-12-22T15:00")).nextChange)
    }

    private fun Agenda.minutesLeft() = sections.single().events.single().minutesLeft

    @Test
    fun agenda_timedEventOnNow_countsWholeMinutesRoundedUp() {
        val event = timed("Call", "2026-12-22T11:00", "2026-12-22T12:15")

        assertEquals(15, build(event).minutesLeft())
        assertEquals(15, build(event, now = noon + 59_999).minutesLeft())
        assertEquals(14, build(event, now = noon + 60_000).minutesLeft())
        assertEquals(1, build(event, now = at("2026-12-22T12:15") - 1).minutesLeft())
    }

    @Test
    fun agenda_notOnOrAllDay_hasNoTimeLeft() {
        assertNull(build(timed("Later", "2026-12-22T13:00", "2026-12-22T14:00")).minutesLeft())
        assertNull(build(allDay("Holiday", "2026-12-22")).minutesLeft())
    }

    @Test
    fun agenda_timeLeft_changesAtEachMinuteBeforeTheEnd() {
        val event = timed("Call", "2026-12-22T11:00", "2026-12-22T12:15")

        assertEquals(noon + 60_000, build(event).nextChange)
        assertEquals(noon + 60_000, build(event, now = noon + 30_000).nextChange)
        assertEquals(at("2026-12-22T12:15"), build(event, now = at("2026-12-22T12:14")).nextChange)
    }

    @Test
    fun agenda_dayOrMoreLeft_showsTheTimeLeftFrom23h59m() {
        val event = timed("Trip", "2026-12-22T11:00", "2026-12-23T18:00")
        val shownFrom = at("2026-12-22T18:01")

        assertNull(build(event).minutesLeft())
        assertEquals(shownFrom, build(event, now = at("2026-12-22T17:00")).nextChange)
        assertNull(build(event, now = shownFrom - 1).minutesLeft())
        assertEquals(1439, build(event, now = shownFrom).minutesLeft())
    }

    @Test
    fun agenda_otherZone_movesDaysAndMidnight() {
        val london = ZoneId.of("Europe/London")
        val late = listOf(timed("Late", "2026-12-23T00:30", "2026-12-23T01:00"))

        fun firstDay(zone: ZoneId) = agenda(late, setOf(1), noon, zone).sections.single().firstDay

        assertEquals(today.plusDays(1), firstDay(zone))
        assertEquals(today, firstDay(london))
        assertEquals(at("2026-12-23T00:00"), agenda(emptyList(), setOf(1), noon, zone).nextChange)
        assertEquals(at("2026-12-23T01:00"), agenda(emptyList(), setOf(1), noon, london).nextChange)
    }

    @Test
    fun timeLeftText_fromAnHour_showsHoursAndTwoDigitMinutes() {
        fun text(minutes: Int) = timeLeftText(minutes, "%1\$d min left", "%1\$dh%2\$02dm left")

        assertEquals("15 min left", text(15))
        assertEquals("59 min left", text(59))
        assertEquals("1h00m left", text(60))
        assertEquals("1h05m left", text(65))
        assertEquals("23h59m left", text(1439))
    }

    @Test
    fun agenda_declinedCancelledOrNotPicked_isNeverShown() {
        val shown = timed("Shown", "2026-12-22T13:00", "2026-12-22T14:00")

        val result = build(
            shown,
            shown.copy(title = "Declined", declined = true),
            shown.copy(title = "Cancelled", cancelled = true),
            timed("Other calendar", "2026-12-22T13:00", "2026-12-22T14:00", calendar = 2),
        )

        assertEquals(listOf(listOf("Shown")), result.titles())
    }

    @Test
    fun locationText_lineBreaks_becomeCommas() {
        assertEquals("Cafe, Voorbeeldstraat 1, Nergenshuizen", locationText(" Cafe ,\r\nVoorbeeldstraat 1\n\nNergenshuizen "))
    }

    @Test
    fun locationText_emptyOrSpaces_isNone() {
        assertNull(locationText(null))
        assertNull(locationText(""))
        assertNull(locationText("  \n "))
    }

    @Test
    fun rowDescription_labelAndLocation_standBetweenTheTimeAndTheCalendar() {
        assertEquals(
            "Title, 12:00, Now, Shed, Work, opens",
            rowDescription("Title", "12:00", "Now", "Shed", "Work", "opens"),
        )
    }

    @Test
    fun rowDescription_noLabelOrLocation_leavesThemOut() {
        assertEquals("Title, 12:00, Work, opens", rowDescription("Title", "12:00", null, null, "Work", "opens"))
    }

    private fun buildToday(vararg events: CalendarEvent, now: Long = noon) = todayEvents(build(*events, now = now))

    @Test
    fun todayEvents_mixedEvents_hasOnlyTodayAllDayFirstThenStartThenTitle() {
        val result = buildToday(
            timed("b", "2026-12-22T14:00", "2026-12-22T15:00"),
            timed("A", "2026-12-22T14:00", "2026-12-22T16:00"),
            allDay("Holiday", "2026-12-22"),
            timed("Since yesterday", "2026-12-21T23:00", "2026-12-22T13:00"),
            allDay("Trip", "2026-12-20", "2026-12-24"),
            timed("Tomorrow", "2026-12-23T00:00", "2026-12-23T01:00"),
            allDay("Tomorrow all day", "2026-12-23"),
        )

        assertEquals(listOf("Trip", "Holiday", "Since yesterday", "A", "b"), result.map { it.event.title })
    }

    @Test
    fun todayEvents_severalDaysOn_haveTheirLastDay() {
        val result = buildToday(
            allDay("Trip", "2026-12-20", "2026-12-24"),
            timed("Stars", "2026-12-22T23:00", "2026-12-23T01:00"),
            allDay("Today", "2026-12-22"),
        )

        assertEquals(listOf(today.plusDays(2), null, today.plusDays(1)), result.map { it.until })
    }

    @Test
    fun todayEvents_aroundMidnight_takesTheNewDay() {
        val late = timed("Late", "2026-12-22T23:00", "2026-12-23T00:00")
        val early = timed("Early", "2026-12-23T00:00", "2026-12-23T01:00")

        val before = buildToday(late, early, now = at("2026-12-23T00:00") - 1)
        val after = buildToday(late, early, now = at("2026-12-23T00:00"))

        assertEquals(listOf("Late"), before.map { it.event.title })
        assertEquals(listOf("Early"), after.map { it.event.title })
    }

    @Test
    fun todayEvents_clockChanges_keepTheDay() {
        val spring = buildToday(
            timed("Night", "2027-03-28T23:30", "2027-03-28T23:45"),
            allDay("Sunday", "2027-03-28"),
            allDay("Monday", "2027-03-29"),
            now = at("2027-03-28T00:00"),
        )
        val autumn = buildToday(
            allDay("Sunday", "2026-10-25"),
            allDay("Monday", "2026-10-26"),
            now = at("2026-10-25T23:59"),
        )

        assertEquals(listOf("Sunday", "Night"), spring.map { it.event.title })
        assertEquals(listOf("Sunday"), autumn.map { it.event.title })
    }

    @Test
    fun todayEvents_nothingLeft_isEmpty() {
        val result = buildToday(
            timed("Done", "2026-12-22T11:00", "2026-12-22T12:00"),
            timed("Tomorrow", "2026-12-23T09:00", "2026-12-23T10:00"),
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun rowTime_onNowWithADayOrMoreLeft_countsAsAllDayOnOneLine() {
        val event = timed("Long", "2026-12-21T09:00", "2026-12-23T18:00")

        assertEquals(RowTime("All day", null), time(event, oneLine = true))
        assertEquals(RowTime("11:00 - 13:00", "Now"), time(event, narrow = true))
    }

    /** Returns the row time of [event] at noon, on the first widget's rows unless [narrow] or [oneLine]. */
    private fun time(event: CalendarEvent, narrow: Boolean = false, oneLine: Boolean = false): RowTime {
        val item = build(event).sections.single().events.single()
        val label = if (!item.onNow) null else if (item.minutesLeft != null) "left" else "Now"
        return rowTime(item, "11:00 - 13:00", "11:00", "All day", label, narrow, oneLine, TimeSetting(), "Until 13:00")
    }

    @Test
    fun rowTime_eventOnNow_showsOnlyTheTimeLeftInANarrowRow() {
        val event = timed("Call", "2026-12-22T11:00", "2026-12-22T13:00")

        assertEquals(RowTime("11:00 - 13:00", "left"), time(event))
        assertEquals(RowTime(null, "left"), time(event, narrow = true))
        assertEquals(RowTime(null, "left"), time(event, oneLine = true))
    }

    @Test
    fun rowTime_onNowWithoutATimeLeft_keepsItsTimeInANarrowRow() {
        val event = allDay("Holiday", "2026-12-22")

        assertEquals(RowTime("11:00 - 13:00", "Now"), time(event, narrow = true))
        assertEquals(RowTime("All day", null), time(event, oneLine = true))
    }

    @Test
    fun rowTime_notOn_showsItsTimeOrOnOneLineItsStart() {
        val event = timed("Later", "2026-12-22T14:00", "2026-12-22T15:00")

        assertEquals(RowTime("11:00 - 13:00", null), time(event, narrow = true))
        assertEquals(RowTime("11:00", null), time(event, oneLine = true))
    }

    /** Returns the titles under the headings of each of the two lists. */
    private fun twoListsTitles(vararg events: CalendarEvent): Pair<List<String>, List<String>> {
        val (left, right) = twoLists(build(*events).sections)
        fun titles(sections: List<AgendaSection>) = sections.flatMap { s -> s.events.map { it.event.title } }
        return titles(left) to titles(right)
    }

    @Test
    fun twoLists_pinnedAndDays_haveThePinnedAndTheFirstDayLeft() {
        val lists = twoListsTitles(
            allDay("Trip", "2026-12-21", "2026-12-23"),
            timed("Today", "2026-12-22T14:00", "2026-12-22T15:00"),
            timed("Tomorrow", "2026-12-23T14:00", "2026-12-23T15:00"),
            timed("Later", "2026-12-24T14:00", "2026-12-24T15:00"),
        )

        assertEquals(listOf("Trip", "Today") to listOf("Tomorrow", "Later"), lists)
    }

    @Test
    fun twoLists_noEventToday_haveTheFirstDayWithEventsLeft() {
        val lists = twoListsTitles(
            timed("Tomorrow", "2026-12-23T14:00", "2026-12-23T15:00"),
            timed("Later", "2026-12-24T14:00", "2026-12-24T15:00"),
        )

        assertEquals(listOf("Tomorrow") to listOf("Later"), lists)
    }

    @Test
    fun twoLists_oneSectionOrOnlyPinned_leaveTheRightEmpty() {
        val one = twoListsTitles(timed("Today", "2026-12-22T14:00", "2026-12-22T15:00"))
        val pinned = twoListsTitles(allDay("Trip", "2026-12-21", "2026-12-23"))

        assertEquals(listOf("Today") to emptyList<String>(), one)
        assertEquals(listOf("Trip") to emptyList<String>(), pinned)
    }

    @Test
    fun nextRedraw_otherBeforeTheChange_isTheOther() {
        assertEquals(noon + 20_000, nextRedraw(noon + 60_000, noon + 20_000, noon))
    }

    @Test
    fun nextRedraw_changeBeforeTheOther_isTheChange() {
        assertEquals(noon + 10_000, nextRedraw(noon + 10_000, noon + 20_000, noon))
    }

    @Test
    fun nextRedraw_otherPassed_isTheChange() {
        assertEquals(noon + 60_000, nextRedraw(noon + 60_000, noon, noon))
    }

    @Test
    fun nextRedraw_noChangeOrOther_isNull() {
        assertNull(nextRedraw(null, 0, noon))
    }

    @Test
    fun agenda_noEvents_isEmptyAndChangesAtMidnight() {
        val result = build()

        assertTrue(result.sections.isEmpty())
        assertEquals(at("2026-12-23T00:00"), result.nextChange)
    }

    private fun build(options: AgendaOptions, vararg events: CalendarEvent) =
        agenda(events.toList(), setOf(1), noon, zone, options)

    @Test
    fun agenda_daysAhead_listsUpToThatDay() {
        val events = arrayOf(
            timed("Tomorrow", "2026-12-23T09:00", "2026-12-23T10:00"),
            timed("Day 2", "2026-12-24T09:00", "2026-12-24T10:00"),
            timed("Day 30", "2027-01-21T09:00", "2027-01-21T10:00"),
            timed("Day 31", "2027-01-22T09:00", "2027-01-22T10:00"),
        )

        assertEquals(listOf(listOf("Tomorrow")), build(AgendaOptions(days = 1), *events).titles())
        assertEquals(
            listOf(listOf("Tomorrow"), listOf("Day 2"), listOf("Day 30")),
            build(AgendaOptions(days = 30), *events).titles(),
        )
    }

    @Test
    fun agenda_endedEventsOn_keepsThoseThatEndedTodayUnderToday() {
        val events = arrayOf(
            timed("Yesterday", "2026-12-21T09:00", "2026-12-21T10:00"),
            timed("Overnight", "2026-12-21T23:00", "2026-12-22T01:00"),
            timed("Morning", "2026-12-22T09:00", "2026-12-22T10:00"),
            timed("Coming", "2026-12-22T14:00", "2026-12-22T15:00"),
        )

        val result = build(AgendaOptions(ended = true), *events)

        assertEquals(listOf(listOf("Overnight", "Morning", "Coming")), result.titles())
        assertEquals(today, result.sections.single().firstDay)
        assertEquals(listOf(true, true, false), result.sections.single().events.map { it.ended })
        assertEquals(at("2026-12-22T14:00"), result.nextChange)
        assertEquals(listOf(listOf("Coming")), build(AgendaOptions(), *events).titles())
    }

    @Test
    fun agenda_allDayOff_leavesAllDayEventsOut() {
        val events = arrayOf(allDay("Holiday", "2026-12-22"), timed("Call", "2026-12-22T14:00", "2026-12-22T15:00"))

        assertEquals(listOf(listOf("Call")), build(AgendaOptions(allDay = false), *events).titles())
    }

    @Test
    fun agenda_invitesOff_leavesUnansweredInvitationsOut() {
        val events = arrayOf(
            timed("Asked", "2026-12-22T14:00", "2026-12-22T15:00").copy(invited = true),
            timed("Mine", "2026-12-22T16:00", "2026-12-22T17:00"),
        )

        assertEquals(listOf(listOf("Mine")), build(AgendaOptions(invites = false), *events).titles())
        assertEquals(listOf(listOf("Asked", "Mine")), build(AgendaOptions(), *events).titles())
    }

    @Test
    fun rowTime_ended_saysSoAlsoWithoutTheTimeLeft() {
        val item = build(AgendaOptions(ended = true), timed("Call", "2026-12-22T09:00", "2026-12-22T10:00"))
            .sections.single().events.single()
        fun shown(oneLine: Boolean, setting: TimeSetting = TimeSetting()) =
            rowTime(item, "09:00 - 10:00", "09:00", "All day", "Ended", false, oneLine, setting, "Until 10:00")

        assertEquals(RowTime("09:00 - 10:00", "Ended"), shown(oneLine = false))
        assertEquals(RowTime(null, "Ended"), shown(oneLine = true))
        assertEquals(RowTime(null, "Ended"), shown(false, TimeSetting(false, false, false, false)))
    }

    @Test
    fun todayEvents_endedEventsOn_listsThem() {
        val agenda = build(AgendaOptions(ended = true), timed("Call", "2026-12-22T09:00", "2026-12-22T10:00"))

        assertEquals(listOf(true), todayEvents(agenda).map { it.ended })
    }

    @Test
    fun agenda_noTimeLeftShown_looksAgainAtTheEndNotEachMinute() {
        val event = timed("Call", "2026-12-22T11:00", "2026-12-22T13:00")

        assertEquals(noon + 60_000, build(AgendaOptions(), event).nextChange)
        val without = build(AgendaOptions(timeLeft = false), event)
        assertEquals(at("2026-12-22T13:00"), without.nextChange)
        assertNull(without.minutesLeft())
    }

    @Test
    fun agenda_noTimeLeftShown_looksAgainAtTheStart() {
        val event = timed("Call", "2026-12-22T13:00", "2026-12-22T14:00")

        val without = build(AgendaOptions(timeLeft = false), event)

        assertEquals(at("2026-12-22T13:00"), without.nextChange)
    }

    @Test
    fun rowTime_choose_showsOnlyWhatIsOnAtAnyWidth() {
        val item = build(timed("Call", "2026-12-22T11:00", "2026-12-22T13:00")).sections.single().events.single()
        fun shown(start: Boolean, end: Boolean, left: Boolean, narrow: Boolean = false) = rowTime(
            item, "11:00 - 13:00", "11:00", "All day", "left", narrow, oneLine = false,
            setting = TimeSetting(automatic = false, start = start, end = end, left = left), endOnly = "Until 13:00",
        )

        assertEquals(RowTime("11:00 - 13:00", "left"), shown(start = true, end = true, left = true, narrow = true))
        assertEquals(RowTime("11:00", null), shown(start = true, end = false, left = false))
        assertEquals(RowTime("Until 13:00", null), shown(start = false, end = true, left = false))
        assertEquals(RowTime(null, "left"), shown(start = false, end = false, left = true))
        val oneLine = rowTime(
            item, "11:00 - 13:00", "11:00", "All day", "left", narrow = false, oneLine = true,
            setting = TimeSetting(automatic = false, start = true, end = true, left = false), endOnly = "Until 13:00",
        )
        assertEquals(RowTime("11:00 - 13:00", null), oneLine)
    }

    @Test
    fun rowTime_chooseAllDay_showsUnlessStartAndEndAreOff() {
        val item = build(allDay("Holiday", "2026-12-22", "2026-12-23")).sections.single().events.single()
        fun shown(start: Boolean, end: Boolean) = rowTime(
            item, "All day", "00:00", "All day", null, narrow = false, oneLine = true,
            setting = TimeSetting(automatic = false, start = start, end = end, left = true), endOnly = "Until 00:00",
        ).time

        assertEquals("All day", shown(start = true, end = false))
        assertEquals("All day", shown(start = false, end = true))
        assertNull(shown(start = false, end = false))
    }

    private fun column(event: CalendarEvent, setting: TimeSetting, until: String? = null) =
        timeColumn(event, setting, "All day", "10:00", "11:00", "Until 11:00", until)

    @Test
    fun timeColumn_timedEvent_showsOnlyTheLinesThatAreOn() {
        val meeting = timed("Meeting", "2026-12-22T10:00", "2026-12-22T11:00")
        fun choose(start: Boolean, end: Boolean) = TimeSetting(automatic = false, start = start, end = end, left = true)

        assertEquals(listOf("10:00", "11:00"), column(meeting, TimeSetting()))
        assertEquals(listOf("10:00", "11:00", "Until 24 Dec"), column(meeting, TimeSetting(), "Until 24 Dec"))
        assertEquals(listOf("10:00"), column(meeting, choose(start = true, end = false), "Until 24 Dec"))
        assertEquals(listOf("Until 11:00"), column(meeting, choose(start = false, end = true)))
        assertEquals(listOf("Until 24 Dec", "11:00"), column(meeting, choose(start = false, end = true), "Until 24 Dec"))
        assertEquals(emptyList<String>(), column(meeting, choose(start = false, end = false)))
    }

    @Test
    fun timeColumn_allDay_saysSoUnlessNothingOfTheTimeShows() {
        val holiday = allDay("Holiday", "2026-12-22", "2026-12-24")
        val off = TimeSetting(automatic = false, start = false, end = false, left = true)

        assertEquals(listOf("All day", "Until 24 Dec"), column(holiday, TimeSetting(), "Until 24 Dec"))
        assertEquals(emptyList<String>(), column(holiday, off, "Until 24 Dec"))
    }

    @Test
    fun cutText_withinTheCap_isLeftWhole() {
        assertEquals("Short title", cutText("Short title"))
        assertEquals("x".repeat(MAX_TEXT), cutText("x".repeat(MAX_TEXT)))
    }

    @Test
    fun cutText_longerThanTheCap_isCutWithEllipsis() {
        val cut = cutText("x".repeat(MAX_TEXT + 50))

        assertEquals(MAX_TEXT + 1, cut.length)
        assertEquals("x".repeat(MAX_TEXT) + "…", cut)
    }

    @Test
    fun cutText_emojiAtTheCap_neverSplitsASurrogatePair() {
        // An emoji is two chars: a high and a low surrogate. The cap may not leave half of one behind
        val text = "x".repeat(MAX_TEXT - 1) + "\uD83D\uDE00" + "tail"
        val cut = cutText(text)

        assertEquals(MAX_TEXT, cut.length)
        assertEquals("x".repeat(MAX_TEXT - 1) + "…", cut)
        assertTrue(cut.all { !it.isSurrogate() })
    }

    private fun length(event: CalendarEvent) =
        eventLength(event, "(%1\$dm)", "(%1\$dh)", "(%1\$dh%2\$02dm)", "(%1\$dd)", "(%1\$dd%2\$dh)")

    @Test
    fun eventLength_underAnHour_showsTheMinutes() {
        assertEquals("(45m)", length(timed("Walk", "2026-12-22T08:00", "2026-12-22T08:45")))
    }

    @Test
    fun eventLength_underADay_showsHoursAndMinutes() {
        assertEquals("(1h)", length(timed("Call", "2026-12-22T14:00", "2026-12-22T15:00")))
        assertEquals("(1h30m)", length(timed("Call", "2026-12-22T14:00", "2026-12-22T15:30")))
        assertEquals("(1h05m)", length(timed("Call", "2026-12-22T14:00", "2026-12-22T15:05")))
        assertEquals("(10h)", length(timed("Conf", "2026-12-22T07:00", "2026-12-22T17:00")))
    }

    @Test
    fun eventLength_fromADay_showsDaysAndHours() {
        assertEquals("(1d)", length(timed("Trip", "2026-12-22T14:00", "2026-12-23T14:00")))
        assertEquals("(1d2h)", length(timed("Trip", "2026-12-22T14:00", "2026-12-23T16:00")))
    }

    @Test
    fun eventLength_noMinutes_isNone() {
        assertNull(length(timed("Zero", "2026-12-22T14:00", "2026-12-22T14:00")))
    }

    @Test
    fun eventLength_allDay_countsItsDays() {
        assertNull(length(allDay("Day", "2026-12-22")))
        assertEquals("(4d)", length(allDay("Trip", "2026-12-22", "2026-12-25")))
    }

    @Test
    fun eventLength_overTheClockChange_countsRealMinutes() {
        // The night of 28 March 2027 has 23 hours: 01:00 to 04:00 is 2 real hours
        assertEquals("(2h)", length(timed("Night", "2027-03-28T01:00", "2027-03-28T04:00")))
    }

    private fun rightTime(
        item: AgendaEvent,
        setting: TimeSetting = TimeSetting(right = true),
        label: String? = null,
        length: String? = null,
    ) = rowTimeRight(item, "14:00", "All day", label, length, setting)

    @Test
    fun rowTimeRight_notOn_showsTheStartWithTheLengthWhenOn() {
        val item = build(timed("Later", "2026-12-22T14:00", "2026-12-22T15:30")).sections.single().events.single()

        assertEquals(RowTime("14:00", null), rightTime(item))
        assertEquals(RowTime("14:00 (1h30m)", null), rightTime(item, TimeSetting(right = true, length = true), length = "(1h30m)"))
        // The length stays away while its choice is off
        assertEquals(RowTime("14:00", null), rightTime(item, length = "(1h30m)"))
    }

    @Test
    fun rowTimeRight_allDay_saysAllDayWithItsDaysWhenTheLengthIsOn() {
        val item = build(allDay("Trip", "2026-12-22", "2026-12-25")).sections.single().events.single()

        assertEquals(RowTime("All day", null), rightTime(item))
        assertEquals(RowTime("All day (4d)", null), rightTime(item, TimeSetting(right = true, length = true), length = "(4d)"))
    }

    @Test
    fun rowTimeRight_allDayOnNow_keepsItsLength() {
        val item = build(allDay("Trip", "2026-12-22", "2026-12-25")).sections.single().events.single()

        assertEquals(true, item.onNow)
        assertEquals(
            RowTime("All day (4d)", null),
            rightTime(item, TimeSetting(right = true, length = true), label = "Now", length = "(4d)"),
        )
    }

    @Test
    fun rowTimeRight_onNow_showsTheTimeLeftOnlyWhenTheSwitchIsOn() {
        val item = build(timed("Call", "2026-12-22T11:00", "2026-12-22T12:15")).sections.single().events.single()

        assertEquals(RowTime(null, "15 min left"), rightTime(item, label = "15 min left"))
        // With the switch off it keeps the start
        assertEquals(
            RowTime("14:00", null),
            rightTime(item, TimeSetting(right = true, left = false), label = "15 min left"),
        )
    }

    @Test
    fun rowTimeRight_onNowWithADayOrMoreLeft_saysAllDay() {
        val item = build(timed("Trip", "2026-12-21T09:00", "2026-12-23T18:00")).sections.single().events.single()

        assertEquals(RowTime("All day", null), rightTime(item, label = "Now"))
    }

    @Test
    fun rowTimeRight_ended_saysEndedAlsoWithoutTheTimeLeft() {
        val item = build(AgendaOptions(ended = true), timed("Call", "2026-12-22T09:00", "2026-12-22T10:00"))
            .sections.single().events.single()

        assertEquals(
            RowTime(null, "Ended"),
            rightTime(item, TimeSetting(right = true, left = false), label = "Ended"),
        )
    }
}
