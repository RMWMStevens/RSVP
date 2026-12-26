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
        change(1) { copy(calendars = setOf(5), days = 3, show = "me") }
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
        store.setLabels(1, 9, setOf("work"))

        assertEquals(emptyMap<Long, Set<String>>(), store.labels(2))
    }

    @Test
    fun shareLabels_aChange_showsInBothAndOwnAgainKeepsACopy() {
        store.setLabels(1, 9, setOf("work"))
        store.shareLabels(2, 1)
        store.setLabels(2, 8, setOf("club"))

        assertEquals(mapOf(9L to setOf("work"), 8L to setOf("club")), store.labels(1))
        assertEquals(listOf(1, 2), store.sharing(1, listOf(1, 2, 3)))

        store.ownLabels(2)
        store.setLabels(2, 9, emptySet())

        assertEquals(setOf("work"), store.labels(1)[9])
        assertEquals(setOf("club"), store.labels(2)[8])
        assertEquals(listOf(2), store.sharing(2, listOf(1, 2)))
    }

    @Test
    fun names_ofSettingsSavedBeforeNames_areMeWorkAndAll() {
        preferences.edit()
            .putInt("widget.1.labelSet", 1)
            .putString("widget.1.show", "me")
            .putStringSet("labels.1.9", setOf("club"))
            .apply()

        assertEquals(LabelNames("me", "work", null), store.names(1))
        assertEquals(listOf("me", "club", "work"), store.knownLabels(1))
        assertEquals("me", store.settings(1).show)
    }

    @Test
    fun changeLabel_rename_changesEveryCalendarAndFilterOfTheWidgetsThatShare() {
        store.setLabels(1, 9, setOf("work", "club"))
        store.setLabels(1, 8, setOf("club"))
        store.shareLabels(2, 1)
        store.setLabels(3, 9, setOf("work"))
        store.setShow(2, "work")
        store.setShow(3, "work")

        store.changeLabel(1, "work", "Job")

        assertEquals(mapOf(9L to setOf("Job", "club"), 8L to setOf("club")), store.labels(2))
        assertEquals("Job", store.settings(2).show)
        assertEquals("Job", store.names(2).work)
        // A widget with labels of its own stays as it is
        assertEquals(setOf("work"), store.labels(3)[9])
        assertEquals("work", store.settings(3).show)
    }

    @Test
    fun clearShow_filterRenamedSinceItWasRead_keepsTheNewName() {
        val store = SettingsStore(FakePreferences())
        store.setShow(1, "Me")

        store.clearShow(1, "me")
        assertEquals("Me", store.settings(1).show)

        store.clearShow(1, "Me")
        assertNull(store.settings(1).show)
    }

    @Test
    fun changeLabel_me_followsAsTheDefaultOrEndsIt() {
        store.setShow(1, "me")

        store.changeLabel(1, "me", "Me")

        assertEquals("Me", store.names(1).me)
        assertEquals("Me", store.settings(1).show)

        store.changeLabel(1, "Me", null)

        assertNull(store.names(1).me)
        assertNull(store.settings(1).show)
        assertEquals(listOf("work"), store.knownLabels(1))
    }

    @Test
    fun changeLabel_remove_comesOffEveryCalendarAndItsFilter() {
        store.setLabels(1, 9, setOf("club", "work"))
        store.setLabels(1, 8, setOf("club"))
        store.setShow(1, "club")

        store.changeLabel(1, "club", null)

        assertEquals(mapOf(9L to setOf("work"), 8L to emptySet()), store.labels(1))
        assertNull(store.settings(1).show)
    }

    @Test
    fun ownLabels_takesTheNamesAlongAndRemoveDropsThem() {
        store.setAllName(1, "All")
        store.changeLabel(1, "me", "Mine")
        store.shareLabels(2, 1)

        store.ownLabels(2)
        store.setAllName(2, null)

        assertEquals(LabelNames("Mine", "work", "All"), store.names(1))
        assertEquals(LabelNames("Mine", "work", null), store.names(2))

        store.remove(intArrayOf(1, 2))

        assertFalse(preferences.all.keys.any { it.startsWith("names.") })
    }

    @Test
    fun remove_oneOfTwoThatShare_keepsTheLabelsUntilBothAreGone() {
        store.setLabels(1, 9, setOf("work"))
        store.shareLabels(2, 1)

        store.remove(intArrayOf(1))

        assertEquals(setOf("work"), store.labels(2)[9])
        assertFalse(preferences.all.keys.any { it.startsWith("widget.1.") })

        store.remove(intArrayOf(2))

        assertFalse(preferences.all.keys.any { it.startsWith("widget.") || it.startsWith("labels.") })
        // The start for a new widget stays
        assertEquals(WidgetSettings(), store.settings(3))
    }

    @Test
    fun settings_eachStyle_comesBackByItsSavedName() {
        val saved = listOf("SYNTH", "CLASSIC", "SUNSET", "TICKET", "BOARD", "MATERIAL", "METRO", "RSVP")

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
