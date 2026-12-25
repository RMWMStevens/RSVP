package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelsTest {

    private fun calendar(id: Long, owned: Boolean = false) =
        PhoneCalendar(id, "Calendar $id", "account", synced = true, owned = owned)

    private val own = calendar(1, owned = true)
    private val both = calendar(2)
    private val none = calendar(3)
    private val calendars = listOf(own, both, none)
    private val picked = mapOf(2L to setOf("work", "me"))
    private val all = setOf(1L, 2L, 3L)

    @Test
    fun labelsOf_ownCalendarWithoutAPick_isMe() {
        assertEquals(setOf("me"), labelsOf(own, emptyMap()))
        assertEquals(emptySet<String>(), labelsOf(none, emptyMap()))
    }

    @Test
    fun labelsOf_ownCalendarWithMeTakenOff_staysWithout() {
        assertEquals(emptySet<String>(), labelsOf(own, mapOf(1L to emptySet())))
    }

    @Test
    fun labelsOf_sharedCalendar_takesTheLabelsOfEveryCopy() {
        val shared = calendar(1, owned = true).copy(ids = setOf(1L, 2L, 3L))

        assertEquals(setOf("me"), labelsOf(shared, emptyMap()))
        assertEquals(setOf("club", "work"), labelsOf(shared, mapOf(2L to setOf("work"), 3L to setOf("club"))))
        // Taken off under one ID stays off, also for a calendar of your own
        assertEquals(emptySet<String>(), labelsOf(shared, mapOf(3L to emptySet())))
    }

    @Test
    fun filterOf_tickAndLabelOnACopy_countForTheCalendar() {
        val shared = listOf(calendar(1).copy(ids = setOf(1L, 2L)))
        val labels = mapOf(2L to setOf("work"))

        val filter = filterOf(shared, ticked = setOf(2L), labels, saved = "work")

        assertEquals(listOf("work"), filter.stepped)
        // The ID that stays, so that the copy's events are not listed too
        assertEquals(setOf(1L), shownCalendars(shared, setOf(2L), labels, filter))
        assertEquals(setOf(1L), shownCalendars(shared, setOf(1L, 2L), labels, Filter(emptyList(), null)))
    }

    @Test
    fun normalizeLabel_spacesAndCase_followsTheKnownSpelling() {
        assertEquals("Work", normalizeLabel("  work ", listOf("Work")))
        assertEquals("me", normalizeLabel("Me", emptyList()))
        assertEquals("12345678", normalizeLabel("12345678", emptyList()))
    }

    @Test
    fun normalizeLabel_emptyTooLongOrAll_isRefused() {
        assertNull(normalizeLabel("   ", emptyList()))
        assertNull(normalizeLabel("123456789", emptyList()))
        assertNull(normalizeLabel(" All ", emptyList()))
    }

    @Test
    fun filterOf_tickedCalendars_offersEachLabelOnceWithMeFirst() {
        val filter = filterOf(calendars, all, picked + (3L to setOf("club")), saved = "work")

        assertEquals(listOf("me", "club", "work"), filter.choices)
        assertEquals(listOf("me", "club", "work"), filter.stepped)
        assertEquals("work", filter.shown)
    }

    @Test
    fun filterOf_labelOfAnUntickedCalendarOnly_isOfferedAndStaysOn() {
        val filter = filterOf(calendars, setOf(1L, 3L), picked, saved = "work")

        assertEquals(listOf("me", "work"), filter.choices)
        assertEquals("work", filter.shown)
        // The widget's own button steps only through the labels of ticked calendars
        assertEquals(listOf("me"), filter.stepped)
    }

    @Test
    fun next_eachTap_goesFromAllThroughTheLabelsToAll() {
        val choices = listOf("me", "work")

        assertEquals("me", Filter(choices, null).next)
        assertEquals("work", Filter(choices, "me").next)
        assertNull(Filter(choices, "work").next)
    }

    @Test
    fun next_shownLabelWithoutATickedCalendar_goesToTheFirstSteppedLabel() {
        val filter = Filter(listOf("me", "work", "family"), "family", listOf("me", "work"))

        assertEquals("me", filter.next)
        assertEquals("work", Filter(listOf("me", "work", "family"), "me", listOf("me", "work")).next)
    }

    @Test
    fun next_noSteppedLabel_goesBackToAll() {
        assertNull(Filter(listOf("family"), "family", emptyList()).next)
        assertNull(Filter(emptyList(), null, emptyList()).next)
    }

    @Test
    fun shownCalendars_aLabel_narrowsToItsTickedCalendars() {
        fun shown(label: String?, ticked: Set<Long> = all) =
            shownCalendars(calendars, ticked, picked, Filter(listOf("me", "work"), label))

        assertEquals(all, shown(null))
        assertEquals(setOf(1L, 2L), shown("me"))
        assertEquals(setOf(2L), shown("work"))
        // Never more than the ticked ones
        assertEquals(setOf(1L), shown("me", ticked = setOf(1L, 3L)))
    }
}
