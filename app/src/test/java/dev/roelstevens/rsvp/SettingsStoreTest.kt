package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsStoreTest {

    private val preferences = FakePreferences()
    private val store = SettingsStore(preferences)

    private fun change(widget: Int, change: WidgetSettings.() -> WidgetSettings) =
        store.save(widget, store.settings(widget).change())

    /** Saves widget 1 as v0.1.6 left a new one: in label set 1, with no name for "me". */
    private fun savedBefore() =
        preferences.edit().putInt("widget.1.labelSet", 1).putInt("nextLabelSet", 2).apply()

    @Test
    fun settings_fromBeforeWidgetsHadTheirOwn_keepsCalendarsAndLook() {
        preferences.edit()
            .putStringSet("calendars", setOf("3", "4"))
            .putString("style", "CLASSIC")
            .putInt("background", 40)
            .apply()

        val settings = store.settings(7)

        assertEquals(setOf(3L, 4L), settings.calendars)
        assertEquals(Look(WidgetStyle.CLASSIC, 40), settings.look)
        assertEquals(14, settings.days)
    }

    @Test
    fun settings_aStoredCleanStyle_fallsBackToSynthAndKeepsTheOtherSettings() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putString("widget.1.style", "CLEAN")
            .putInt("widget.1.background", 40)
            .putInt("widget.1.space", 120)
            .putInt("widget.1.daySpace", 80)
            .putInt("widget.1.eventText", 110)
            .putInt("widget.1.dateText", 90)
            .apply()

        val look = store.settings(1).look

        assertEquals(
            Look(WidgetStyle.SYNTH, 40, space = 120, daySpace = 80, eventText = 110, dateText = 90),
            look,
        )
    }

    @Test
    fun settings_aWidgetSavedWithoutTheSliders_startsAtTheStartValues() {
        preferences.edit().putInt("widget.1.labelSet", 1).putString("widget.1.style", "CLASSIC").apply()

        val look = store.settings(1).look

        assertEquals(Look(WidgetStyle.CLASSIC, 0, space = 60, daySpace = 40, eventText = 100, dateText = 80), look)
    }

    @Test
    fun save_theSliders_comeBackForThatWidgetAndStartANewOne() {
        val sliders = Look(WidgetStyle.SYNTH, 0, space = 140, daySpace = 100, eventText = 80, dateText = 130)
        store.settings(1)
        store.settings(2)

        change(1) { copy(look = sliders) }

        assertEquals(sliders, store.settings(1).look)
        assertEquals(Look(WidgetStyle.SYNTH, 0), store.settings(2).look)
        assertEquals(sliders, store.settings(3).look)
    }

    @Test
    fun save_oneWidget_leavesTheOtherAsItIs() {
        store.settings(1)
        store.settings(2)

        change(1) { copy(calendars = setOf(5), days = 3, time = TimeSetting(false, true, false, true)) }

        assertEquals(3, store.settings(1).days)
        assertEquals(TimeSetting(false, true, false, true), store.settings(1).time)
        assertEquals(WidgetSettings(), store.settings(2))
    }

    @Test
    fun settings_aNewWidget_startsWithWhatChangedLastWithoutTheFilter() {
        store.settings(1)
        store.settings(2)
        change(1) { copy(calendars = setOf(5), days = 3, show = "Me") }
        // The second widget still has 14 days: changing its style must not bring those back
        change(2) { copy(look = Look(WidgetStyle.CLASSIC, 20)) }

        val settings = store.settings(3)

        assertEquals(setOf(5L), settings.calendars)
        assertEquals(3, settings.days)
        assertEquals(Look(WidgetStyle.CLASSIC, 20), settings.look)
        assertNull(settings.show)
    }

    @Test
    fun setLabels_aNewWidget_doesNotGetThem() {
        store.setLabels(1, 9, setOf("Work"))

        assertEquals(emptyMap<Long, Set<String>>(), store.labels(2))
    }

    @Test
    fun shareLabels_aChange_showsInBothAndOwnAgainKeepsACopy() {
        store.setLabels(1, 9, setOf("Work"))
        store.shareLabels(2, 1)
        store.setLabels(2, 8, setOf("Club"))

        assertEquals(mapOf(9L to setOf("Work"), 8L to setOf("Club")), store.labels(1))
        assertEquals(listOf(1, 2), store.sharing(1, listOf(1, 2, 3)))

        store.ownLabels(2)
        store.setLabels(2, 9, emptySet())

        assertEquals(setOf("Work"), store.labels(1)[9])
        assertEquals(setOf("Club"), store.labels(2)[8])
        assertEquals(listOf(2), store.sharing(2, listOf(1, 2)))
    }

    @Test
    fun names_ofSettingsSavedBeforeNames_areMeAndAll() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putString("widget.1.show", "Me")
            .putStringSet("labels.1.9", setOf("Club"))
            .apply()

        assertEquals(LabelNames("Me", null), store.names(1))
        assertEquals("Me", store.settings(1).show)
    }

    @Test
    fun labels_savedWithoutCapitals_readWithThemAndMeOnce() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putStringSet("labels.1.8", setOf("me", "work"))
            .putStringSet("labels.1.9", setOf("Me", "me"))
            .apply()

        assertEquals(mapOf(8L to setOf("Me", "Work"), 9L to setOf("Me")), store.labels(1))
    }

    @Test
    fun names_savedWithoutCapitals_readWithThem() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putString("names.1.me", "mine")
            .putString("names.1.all", "every")
            .apply()

        assertEquals(LabelNames("Mine", "Every"), store.names(1))
    }

    @Test
    fun names_allSavedAsItsOwnName_isTheDefault() {
        preferences.edit().putInt("widget.1.labelSet", 1).putString("names.1.all", "All").apply()

        assertNull(store.names(1).all)
    }

    @Test
    fun changeLabel_savedWithoutCapitals_changesCalendarsAndFilter() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putString("widget.1.show", "work")
            .putStringSet("labels.1.8", setOf("me", "work"))
            .apply()
        assertEquals("Work", store.settings(1).show)

        store.changeLabel(1, "Work", "Job")

        assertEquals(setOf("Me", "Job"), store.labels(1)[8])
        assertEquals("Job", store.settings(1).show)
    }

    @Test
    fun changeLabel_rename_changesEveryCalendarAndFilterOfTheWidgetsThatShare() {
        store.setLabels(1, 9, setOf("Work", "Club"))
        store.setLabels(1, 8, setOf("Club"))
        store.shareLabels(2, 1)
        store.setLabels(3, 9, setOf("Work"))
        store.setShow(2, "Work")
        store.setShow(3, "Work")

        store.changeLabel(1, "Work", "Job")

        assertEquals(mapOf(9L to setOf("Job", "Club"), 8L to setOf("Club")), store.labels(2))
        assertEquals("Job", store.settings(2).show)
        // A widget with labels of its own stays as it is
        assertEquals(setOf("Work"), store.labels(3)[9])
        assertEquals("Work", store.settings(3).show)
    }

    @Test
    fun clearShow_filterRenamedSinceItWasRead_keepsTheNewName() {
        val store = SettingsStore(FakePreferences())
        store.setShow(1, "Mine")

        store.clearShow(1, "Me")
        assertEquals("Mine", store.settings(1).show)
        store.setShow(1, "Me")

        store.clearShow(1, "Me")
        assertNull(store.settings(1).show)
    }

    @Test
    fun names_aNewWidget_haveNoMeNextToAWidgetThatKeepsIt() {
        savedBefore()

        assertNull(store.names(2).me)
        assertEquals("Me", store.names(1).me)
    }

    @Test
    fun setCalendarLabels_aNewLabel_ticksTheCalendarInThatWidgetOnly() {
        store.settings(2)

        store.setCalendarLabels(1, setOf(9, 90), emptySet(), setOf("Work"))

        assertEquals(setOf(9L, 90L), store.settings(1).calendars)
        assertEquals(setOf("Work"), store.labels(1)[9])
        assertEquals(emptySet<Long>(), store.settings(2).calendars)
    }

    @Test
    fun setCalendarLabels_aLabelTakenOffRenamedOrShared_leavesTheTicks() {
        store.setCalendarLabels(1, setOf(9), emptySet(), setOf("Work", "Club"))
        change(1) { copy(calendars = emptySet()) }

        store.setCalendarLabels(1, setOf(9), setOf("Work", "Club"), setOf("Work"))
        store.changeLabel(1, "Work", "Job")
        store.shareLabels(2, 1)

        assertEquals(emptySet<Long>(), store.settings(1).calendars)
        assertEquals(emptySet<Long>(), store.settings(2).calendars)
    }

    @Test
    fun changeLabel_me_followsAsTheDefaultOrEndsIt() {
        savedBefore()
        store.setShow(1, "Me")

        store.changeLabel(1, "Me", "ME")

        assertEquals("ME", store.names(1).me)
        assertEquals("ME", store.settings(1).show)

        store.changeLabel(1, "ME", null)

        assertNull(store.names(1).me)
        assertNull(store.settings(1).show)
    }

    @Test
    fun changeLabel_remove_comesOffEveryCalendarAndItsFilter() {
        store.setLabels(1, 9, setOf("Club", "Work"))
        store.setLabels(1, 8, setOf("Club"))
        store.setShow(1, "Club")

        store.changeLabel(1, "Club", null)

        assertEquals(mapOf(9L to setOf("Work"), 8L to emptySet()), store.labels(1))
        assertNull(store.settings(1).show)
    }

    @Test
    fun ownLabels_takesTheNamesAlongAndRemoveDropsThem() {
        savedBefore()
        store.setAllName(1, "Every")
        store.changeLabel(1, "Me", "Mine")
        store.shareLabels(2, 1)

        store.ownLabels(2)
        store.setAllName(2, null)

        assertEquals(LabelNames("Mine", "Every"), store.names(1))
        assertEquals(LabelNames("Mine", null), store.names(2))

        store.remove(intArrayOf(1, 2))

        assertFalse(preferences.all.keys.any { it.startsWith("names.") })
    }

    @Test
    fun remove_oneOfTwoThatShare_keepsTheLabelsUntilBothAreGone() {
        store.setLabels(1, 9, setOf("Work"))
        store.shareLabels(2, 1)

        store.remove(intArrayOf(1))

        assertEquals(setOf("Work"), store.labels(2)[9])
        assertFalse(preferences.all.keys.any { it.startsWith("widget.1.") })

        store.remove(intArrayOf(2))

        assertFalse(preferences.all.keys.any { it.startsWith("widget.") || it.startsWith("labels.") })
        // The start for a new widget stays
        assertEquals(WidgetSettings(), store.settings(3))
    }

    @Test
    fun settings_eachStyle_comesBackByItsSavedName() {
        val saved = listOf("RSVP", "SYNTH", "CLASSIC", "SUNSET", "TICKET", "BOARD", "MATERIAL", "METRO")

        // A widget takes over the style saved before it had its own, so each name gets a widget of its own
        val found = saved.mapIndexed { widget, name ->
            preferences.edit().putString("style", name).apply()
            store.settings(widget).look.style
        }

        assertEquals(WidgetStyle.entries.toList(), found)
        preferences.edit().remove("style").apply()
        assertEquals(WidgetStyle.SYNTH, store.settings(saved.size).look.style)
    }

    @Test
    fun settings_aWidgetSavedWithoutTheTimePlace_startsLeftAndStart() {
        preferences.edit().putInt("widget.1.labelSet", 1).apply()

        val time = store.settings(1).time

        assertEquals(TimeSetting(), time)
        assertFalse(time.right)
        assertFalse(time.length)
    }

    @Test
    fun save_theTimePlaceAndLength_comeBackForThatWidgetAndStartANewOne() {
        store.settings(1)
        store.settings(2)

        change(1) { copy(time = time.copy(right = true, length = true)) }

        assertEquals(TimeSetting(right = true, length = true), store.settings(1).time)
        assertEquals(TimeSetting(), store.settings(2).time)
        assertEquals(TimeSetting(right = true, length = true), store.settings(3).time)
    }

    @Test
    fun save_backToTheLeft_keepsTheEarlierChoice() {
        change(1) { copy(time = TimeSetting(automatic = false, start = true, end = false, left = false)) }
        change(1) { copy(time = time.copy(right = true, length = true)) }

        change(1) { copy(time = time.copy(right = false)) }

        assertEquals(
            TimeSetting(automatic = false, start = true, end = false, left = false, length = true),
            store.settings(1).time,
        )
    }
}
