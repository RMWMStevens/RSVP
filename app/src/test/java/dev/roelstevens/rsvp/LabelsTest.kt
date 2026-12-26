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
        assertEquals(setOf("me"), labelsOf(own, emptyMap(), "me"))
        assertEquals(emptySet<String>(), labelsOf(none, emptyMap(), "me"))
    }

    @Test
    fun labelsOf_ownCalendarWithMeTakenOff_staysWithout() {
        assertEquals(emptySet<String>(), labelsOf(own, mapOf(1L to emptySet()), "me"))
    }

    @Test
    fun labelsOf_sharedCalendar_takesTheLabelsOfEveryCopy() {
        val shared = calendar(1, owned = true).copy(ids = setOf(1L, 2L, 3L))

        assertEquals(setOf("me"), labelsOf(shared, emptyMap(), "me"))
        assertEquals(setOf("club", "work"), labelsOf(shared, mapOf(2L to setOf("work"), 3L to setOf("club")), "me"))
        // Taken off under one ID stays off, also for a calendar of your own
        assertEquals(emptySet<String>(), labelsOf(shared, mapOf(3L to emptySet()), "me"))
    }

    @Test
    fun filterOf_tickAndLabelOnACopy_countForTheCalendar() {
        val shared = listOf(calendar(1).copy(ids = setOf(1L, 2L)))
        val labels = mapOf(2L to setOf("work"))

        val filter = filterOf(shared, ticked = setOf(2L), labels, saved = "work", LabelNames())

        assertEquals(listOf("work"), filter.stepped)
        // The ID that stays, so that the copy's events are not listed too
        assertEquals(setOf(1L), shownCalendars(shared, setOf(2L), labels, filter))
        assertEquals(setOf(1L), shownCalendars(shared, setOf(1L, 2L), labels, Filter(emptyList(), null)))
    }

    @Test
    fun normalizeLabel_spacesAndCase_followsTheKnownSpelling() {
        assertEquals("Work", normalizeLabel("  work ", listOf("Work")))
        assertEquals("Me", normalizeLabel("me", listOf("Me")))
        assertEquals("12345678", normalizeLabel("12345678", emptyList()))
    }

    @Test
    fun labelFault_emptyTooLongTakenOrAll_isNamed() {
        assertEquals(NameFault.LENGTH, labelFault("", emptyList(), null))
        assertEquals(NameFault.LENGTH, labelFault("123456789", emptyList(), null))
        assertEquals(NameFault.TAKEN, labelFault("All", emptyList(), null))
        assertEquals(NameFault.TAKEN, labelFault("every", emptyList(), "Every"))
        assertEquals(NameFault.TAKEN, labelFault("Work", listOf("work"), null))
        // A change of case only: the renamed label is not among the others
        assertNull(labelFault("Me", listOf("work"), null))
    }

    @Test
    fun ownAllName_emptyOrAll_isNull() {
        assertNull(ownAllName("  "))
        assertNull(ownAllName("all"))
    }

    @Test
    fun ownAllName_allWithACapital_isKeptTrimmed() {
        assertEquals("All", ownAllName(" All "))
    }

    @Test
    fun allNameFault_aLabelsNameOrTooLong_isNamed() {
        assertNull(allNameFault("All", listOf("me")))
        assertNull(allNameFault(null, listOf("me")))
        assertEquals(NameFault.TAKEN, allNameFault("Me", listOf("me")))
        assertEquals(NameFault.LENGTH, allNameFault("123456789", emptyList()))
    }

    @Test
    fun filterOf_aRenamedOrRemovedMe_isTheDefaultOfYourOwnCalendars() {
        val renamed = filterOf(calendars, all, picked, saved = "Mine", LabelNames(me = "Mine"))

        assertEquals(listOf("Mine", "me", "work"), renamed.choices)
        assertEquals(setOf(1L), shownCalendars(calendars, all, picked, renamed))

        val removed = filterOf(calendars, all, emptyMap(), saved = "me", LabelNames(me = null))

        assertEquals(emptyList<String>(), removed.choices)
        assertNull(removed.shown)
    }

    @Test
    fun labelsInUse_noCalendarHasMeOrWork_listsNeither() {
        val picked = mapOf(1L to setOf("club"))

        // "me" is still on the names, and "all" with its own name is no label
        assertEquals(listOf("club"), labelsInUse(calendars, picked, "me"))
    }

    @Test
    fun labelsInUse_afterARename_hasTheNewNameOnly() {
        val store = SettingsStore(FakePreferences())
        store.setLabels(1, 2, setOf("me", "work"))
        store.shareLabels(2, 1)

        store.changeLabel(1, "me", "Mine")
        store.changeLabel(1, "work", "Job")

        // Both widgets of the set, and your own calendar through its default
        listOf(1, 2).forEach { widget ->
            assertEquals(listOf("Mine", "Job"), labelsInUse(calendars, store.labels(widget), store.names(widget).me))
        }
    }

    @Test
    fun filterOf_tickedCalendars_offersEachLabelOnceWithMeFirst() {
        val filter = filterOf(calendars, all, picked + (3L to setOf("club")), saved = "work", LabelNames())

        assertEquals(listOf("me", "club", "work"), filter.choices)
        assertEquals(listOf("me", "club", "work"), filter.stepped)
        assertEquals("work", filter.shown)
    }

    @Test
    fun filterOf_labelOfAnUntickedCalendarOnly_isOfferedAndStaysOn() {
        val filter = filterOf(calendars, setOf(1L, 3L), picked, saved = "work", LabelNames())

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
