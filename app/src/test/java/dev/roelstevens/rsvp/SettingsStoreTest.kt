package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        change(2) { copy(look = Look(WidgetStyle.CLEAN, 20)) }

        val settings = store.settings(3)

        assertEquals(setOf(5L), settings.calendars)
        assertEquals(3, settings.days)
        assertEquals(Look(WidgetStyle.CLEAN, 20), settings.look)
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
        val saved = listOf("SYNTH", "CLEAN", "CLASSIC", "SUNSET", "TICKET", "BOARD", "MATERIAL", "METRO")

        // A widget takes over the style saved before it had its own, so each name gets a widget of its own
        val found = saved.mapIndexed { widget, name ->
            preferences.edit().putString("style", name).apply()
            store.settings(widget).look.style
        }

        assertEquals(WidgetStyle.entries.toList(), found)
        preferences.edit().remove("style").apply()
        assertEquals(WidgetStyle.SYNTH, store.settings(saved.size).look.style)
    }
}
