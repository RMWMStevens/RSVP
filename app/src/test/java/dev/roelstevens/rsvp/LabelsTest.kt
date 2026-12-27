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
    private val picked = mapOf(2L to setOf("Work", "Me"))
    private val all = setOf(1L, 2L, 3L)

    @Test
    fun labelsOf_ownCalendarWithoutAPick_isMe() {
        assertEquals(setOf("Me"), labelsOf(own, emptyMap(), "Me"))
        assertEquals(emptySet<String>(), labelsOf(none, emptyMap(), "Me"))
    }

    @Test
    fun labelsOf_ownCalendarWithMeTakenOff_staysWithout() {
        assertEquals(emptySet<String>(), labelsOf(own, mapOf(1L to emptySet()), "Me"))
    }

    @Test
    fun labelsOf_sharedCalendar_takesTheLabelsOfEveryCopy() {
        val shared = calendar(1, owned = true).copy(ids = setOf(1L, 2L, 3L))

        assertEquals(setOf("Me"), labelsOf(shared, emptyMap(), "Me"))
        assertEquals(setOf("Club", "Work"), labelsOf(shared, mapOf(2L to setOf("Work"), 3L to setOf("Club")), "Me"))
        // Taken off under one ID stays off, also for a calendar of your own
        assertEquals(emptySet<String>(), labelsOf(shared, mapOf(3L to emptySet()), "Me"))
    }

    @Test
    fun filterOf_tickAndLabelOnACopy_countForTheCalendar() {
        val shared = listOf(calendar(1).copy(ids = setOf(1L, 2L)))
        val labels = mapOf(2L to setOf("Work"))

        val filter = filterOf(shared, ticked = setOf(2L), labels, saved = "Work", LabelNames())

        assertEquals(listOf("Work"), filter.stepped)
        // The ID that stays, so that the copy's events are not listed too
        assertEquals(setOf(1L), shownCalendars(shared, setOf(2L), labels, filter))
        assertEquals(setOf(1L), shownCalendars(shared, setOf(1L, 2L), labels, Filter(emptyList(), null)))
    }

    @Test
    fun normalizeLabel_spacesAndCase_followsTheKnownSpelling() {
        assertEquals("WORK", normalizeLabel("  work ", listOf("WORK")))
        assertEquals("Me", normalizeLabel("me", listOf("Me")))
        // A new label gets a capital
        assertEquals("Club", normalizeLabel(" club", emptyList()))
        assertEquals("12345678", normalizeLabel("12345678", emptyList()))
    }

    @Test
    fun labelFault_emptyTooLongTakenOrAll_isNamed() {
        assertEquals(NameFault.LENGTH, labelFault("", emptyList(), null))
        assertEquals(NameFault.LENGTH, labelFault("123456789", emptyList(), null))
        assertEquals(NameFault.TAKEN, labelFault("All", emptyList(), null))
        assertEquals(NameFault.TAKEN, labelFault("every", emptyList(), "Every"))
        assertEquals(NameFault.TAKEN, labelFault("Work", listOf("Work"), null))
        // A change of case only: the renamed label is not among the others
        assertNull(labelFault("Me", listOf("Work"), null))
    }

    @Test
    fun ownAllName_emptyOrAll_isNull() {
        assertNull(ownAllName("  "))
        assertNull(ownAllName("all"))
        assertNull(ownAllName(" All "))
    }

    @Test
    fun ownAllName_anotherName_isTrimmedAndCapitalized() {
        assertEquals("Every", ownAllName(" every "))
    }

    @Test
    fun allNameFault_aLabelsNameOrTooLong_isNamed() {
        assertNull(allNameFault("Every", listOf("Me")))
        assertNull(allNameFault(null, listOf("Me")))
        assertEquals(NameFault.TAKEN, allNameFault("Me", listOf("Me")))
        assertEquals(NameFault.LENGTH, allNameFault("123456789", emptyList()))
    }

    @Test
    fun filterOf_aRenamedOrRemovedMe_isTheDefaultOfYourOwnCalendars() {
        val renamed = filterOf(calendars, all, picked, saved = "Mine", LabelNames(me = "Mine"))

        assertEquals(listOf("Mine", "Me", "Work"), renamed.choices)
        assertEquals(setOf(1L), shownCalendars(calendars, all, picked, renamed))

        val removed = filterOf(calendars, all, emptyMap(), saved = "Me", LabelNames(me = null))

        assertEquals(emptyList<String>(), removed.choices)
        assertNull(removed.shown)
    }

    @Test
    fun labelsInUse_noCalendarHasMeOrWork_listsNeither() {
        val picked = mapOf(1L to setOf("Club"))

        // "Me" is the default, but no calendar has it
        assertEquals(listOf("Club"), labelsInUse(calendars, picked, "Me"))
    }

    @Test
    fun labelsInUse_afterARename_hasTheNewNameOnly() {
        // A widget from before new ones started without "Me"
        val preferences = FakePreferences()
        preferences.edit().putInt("widget.1.labelSet", 1).putInt("nextLabelSet", 2).apply()
        val store = SettingsStore(preferences)
        store.setLabels(1, 2, setOf("Me", "Work"))
        store.shareLabels(2, 1)

        store.changeLabel(1, "Me", "Mine")
        store.changeLabel(1, "Work", "Job")

        // Both widgets of the set, and your own calendar through its default
        listOf(1, 2).forEach { widget ->
            assertEquals(listOf("Mine", "Job"), labelsInUse(calendars, store.labels(widget), store.names(widget).me))
        }
    }

    @Test
    fun filterOf_tickedCalendars_offersEachLabelOnceWithMeFirst() {
        val filter = filterOf(calendars, all, picked + (3L to setOf("Club")), saved = "Work", LabelNames())

        assertEquals(listOf("Me", "Club", "Work"), filter.choices)
        assertEquals(listOf("Me", "Club", "Work"), filter.stepped)
        assertEquals("Work", filter.shown)
    }

    @Test
    fun filterOf_labelOfAnUntickedCalendarOnly_isOfferedAndStaysOn() {
        val filter = filterOf(calendars, setOf(1L, 3L), picked, saved = "Work", LabelNames())

        assertEquals(listOf("Me", "Work"), filter.choices)
        assertEquals("Work", filter.shown)
        // The widget's own button steps only through the labels of ticked calendars
        assertEquals(listOf("Me"), filter.stepped)
    }

    @Test
    fun next_eachTap_goesFromAllThroughTheLabelsToAll() {
        val choices = listOf("Me", "Work")

        assertEquals("Me", Filter(choices, null).next)
        assertEquals("Work", Filter(choices, "Me").next)
        assertNull(Filter(choices, "Work").next)
    }

    @Test
    fun next_shownLabelWithoutATickedCalendar_goesToTheFirstSteppedLabel() {
        val filter = Filter(listOf("Me", "Work", "Family"), "Family", listOf("Me", "Work"))

        assertEquals("Me", filter.next)
        assertEquals("Work", Filter(listOf("Me", "Work", "Family"), "Me", listOf("Me", "Work")).next)
    }

    @Test
    fun next_noSteppedLabel_goesBackToAll() {
        assertNull(Filter(listOf("Family"), "Family", emptyList()).next)
        assertNull(Filter(emptyList(), null, emptyList()).next)
    }

    @Test
    fun shownCalendars_aLabel_narrowsToItsTickedCalendars() {
        fun shown(label: String?, ticked: Set<Long> = all) =
            shownCalendars(calendars, ticked, picked, Filter(listOf("Me", "Work"), label))

        assertEquals(all, shown(null))
        assertEquals(setOf(1L, 2L), shown("Me"))
        assertEquals(setOf(2L), shown("Work"))
        // Never more than the ticked ones
        assertEquals(setOf(1L), shown("Me", ticked = setOf(1L, 3L)))
    }
}
