package dev.roelstevens.rsvp

import android.content.SharedPreferences

// What each placed widget is set to show. Each widget has its own settings, a snapshot of those changed last,
// and points to a set of calendar labels, which other widgets can point to as well.

private const val CALENDARS = "calendars"
private const val STYLE = "style"
private const val BACKGROUND = "background"
private const val SPACE_PERCENT = "space"
private const val DAY_SPACE_PERCENT = "daySpace"
private const val EVENT_TEXT_PERCENT = "eventText"
private const val DATE_TEXT_PERCENT = "dateText"
private const val DAYS = "days"
private const val TIME_AUTOMATIC = "timeAutomatic"
private const val TIME_START = "timeStart"
private const val TIME_END = "timeEnd"
private const val TIME_LEFT = "timeLeft"
private const val TIME_RIGHT = "timeRight"
private const val TIME_LENGTH = "timeLength"
private const val LOCATION = "location"
private const val ENDED = "ended"
private const val ALL_DAY = "allDay"
private const val INVITES = "invites"
private const val SHOW = "show"
private const val LABEL_SET = "labelSet"
private const val NEXT_LABEL_SET = "nextLabelSet"
/** The ends of the keys of a set's names. Lowercase: saved settings have them so. */
private const val ME_NAME = "me"
private const val ALL_NAME = "all"

/** The most days after today that a widget can list. */
const val MAX_DAYS = 30

/**
 * What an event's row shows for its time: Automatic, or only what is switched on. With [right] the time stands
 * at the right of the title's first line and shows the start, with [length] its length too; [automatic],
 * [start] and [end] keep their values for when the time goes back to the left.
 */
data class TimeSetting(
    val automatic: Boolean = true,
    val start: Boolean = true,
    val end: Boolean = true,
    val left: Boolean = true,
    val right: Boolean = false,
    val length: Boolean = false,
)

/** What one widget shows, apart from its calendar labels. */
data class WidgetSettings(
    val calendars: Set<Long> = emptySet(),
    val look: Look = Look(WidgetStyle.SYNTH, 0),
    val days: Int = DAYS_AHEAD,
    val time: TimeSetting = TimeSetting(),
    val location: Boolean = true,
    /** Whether events that ended today stay in the list. */
    val ended: Boolean = false,
    val allDay: Boolean = true,
    /** Whether invitations without an answer show. */
    val invites: Boolean = true,
    /** The label that filters the list, null for all. */
    val show: String? = null,
)

/**
 * The settings in [preferences]. Every change to a widget also becomes the template that a new widget starts
 * from, except its filter and labels. The template keys are those of the settings before widgets had their
 * own. Safe to use from the drawing thread and the screen at once.
 */
class SettingsStore(private val preferences: SharedPreferences) {

    /** Returns the settings of [widget]. The first call for a widget saves the template for it. */
    fun settings(widget: Int): WidgetSettings = synchronized(preferences) {
        ensure(widget)
        read(prefix(widget)).copy(show = label(prefix(widget) + SHOW))
    }

    /** Saves [settings] for [widget]. What changed also becomes the start for new widgets. */
    fun save(widget: Int, settings: WidgetSettings) = synchronized(preferences) {
        ensure(widget)
        val editor = preferences.edit()
        // Only what changed: an older value of another setting in this widget must not come back
        write(editor, "", settings, unchanged = read(prefix(widget)))
        write(editor, prefix(widget), settings)
        editor.putString(prefix(widget) + SHOW, settings.show)
        editor.apply()
    }

    /** Saves the label that filters [widget], null for all. */
    fun setShow(widget: Int, label: String?) = synchronized(preferences) {
        ensure(widget)
        preferences.edit().putString(prefix(widget) + SHOW, label).apply()
    }

    /**
     * Switches [widget]'s filter off when it still is [label]: a rename on another thread may have saved a new
     * name since [label] was read.
     */
    fun clearShow(widget: Int, label: String?) = synchronized(preferences) {
        ensure(widget)
        if (label(prefix(widget) + SHOW) == label) setShow(widget, null)
    }

    /** Returns the labels picked per calendar in [widget]'s set. */
    fun labels(widget: Int): Map<Long, Set<String>> = synchronized(preferences) {
        ensure(widget)
        val start = labelPrefix(labelSet(widget))
        preferences.all.keys.filter { it.startsWith(start) }.associate { key ->
            key.removePrefix(start).toLong() to
                preferences.getStringSet(key, null).orEmpty().map { it.capitalized() }.toSet()
        }
    }

    /** Saves the labels of [calendar] in [widget]'s set, which every widget with that set shows. */
    fun setLabels(widget: Int, calendar: Long, labels: Set<String>) = synchronized(preferences) {
        ensure(widget)
        preferences.edit().putStringSet("${labelPrefix(labelSet(widget))}$calendar", labels).apply()
    }

    /**
     * Saves [labels] for the calendar of [ids] in [widget]'s set, under every ID, so that a label taken off does
     * not come back through a copy. A calendar that gets a label it did not have in [before] is also ticked in
     * [widget], so that "All" shows it. Taking a label off leaves the tick as it is.
     */
    fun setCalendarLabels(widget: Int, ids: Set<Long>, before: Set<String>, labels: Set<String>) =
        synchronized(preferences) {
            ids.forEach { setLabels(widget, it, labels) }
            if ((labels - before).isNotEmpty()) {
                val settings = settings(widget)
                save(widget, settings.copy(calendars = settings.calendars + ids))
            }
        }

    /** Returns what [widget]'s set calls "me" and "all". */
    fun names(widget: Int): LabelNames = synchronized(preferences) {
        ensure(widget)
        val start = namePrefix(labelSet(widget))
        // An empty name is a removed label
        LabelNames(
            me = preferences.getString(start + ME_NAME, ME)?.ifEmpty { null }?.capitalized(),
            // "All" saved as an own name is the default
            all = label(start + ALL_NAME)?.takeUnless { it == ALL },
        )
    }

    /**
     * Gives [label] in [widget]'s set the name [name], or removes it when [name] is null: on every calendar,
     * as your own calendars' default, and in the filter of every widget with that set.
     */
    fun changeLabel(widget: Int, label: String, name: String?) = synchronized(preferences) {
        val names = names(widget)
        val set = labelSet(widget)
        val editor = preferences.edit()
        labels(widget).filterValues { label in it }.forEach { (calendar, picked) ->
            editor.putStringSet("${labelPrefix(set)}$calendar", picked - label + listOfNotNull(name))
        }
        if (names.me == label) editor.putString(namePrefix(set) + ME_NAME, name.orEmpty())
        preferences.all
            .filter { (key, value) -> key.endsWith(".$LABEL_SET") && value == set }
            .map { (key, _) -> key.removeSuffix(LABEL_SET) + SHOW }
            .filter { label(it) == label }
            .forEach { editor.putString(it, name) }
        editor.apply()
    }

    /** Saves the own name for "all" in [widget]'s set, null for "all". */
    fun setAllName(widget: Int, name: String?) = synchronized(preferences) {
        ensure(widget)
        preferences.edit().putString(namePrefix(labelSet(widget)) + ALL_NAME, name).apply()
    }

    /** Returns [widget] and those of [placed] that share its labels. */
    fun sharing(widget: Int, placed: List<Int>): List<Int> = synchronized(preferences) {
        ensure(widget)
        listOf(widget) + placed.filter { it != widget && isKnown(it) && labelSet(it) == labelSet(widget) }
    }

    /** Lets [widget] use the labels of [other]: a change shows in both. */
    fun shareLabels(widget: Int, other: Int) = synchronized(preferences) {
        ensure(widget)
        ensure(other)
        preferences.edit().putInt(prefix(widget) + LABEL_SET, labelSet(other)).apply()
        dropUnusedSets()
    }

    /** Gives [widget] its own copy of the labels it uses. */
    fun ownLabels(widget: Int) = synchronized(preferences) {
        val labels = labels(widget)
        val names = namePrefix(labelSet(widget))
        val set = newSet()
        val editor = preferences.edit().putInt(prefix(widget) + LABEL_SET, set)
        labels.forEach { (calendar, picked) -> editor.putStringSet("${labelPrefix(set)}$calendar", picked) }
        preferences.all.filterKeys { it.startsWith(names) }.forEach { (key, value) ->
            editor.putString(namePrefix(set) + key.removePrefix(names), value as String)
        }
        editor.apply()
        dropUnusedSets()
    }

    /** Removes the settings of widgets that are gone, and the labels that no widget uses anymore. */
    fun remove(widgets: IntArray) = synchronized(preferences) {
        val gone = widgets.map { prefix(it) }
        val editor = preferences.edit()
        preferences.all.keys.filter { key -> gone.any { key.startsWith(it) } }.forEach { editor.remove(it) }
        editor.apply()
        dropUnusedSets()
    }

    private fun prefix(widget: Int) = "widget.$widget."

    /** Returns the label or name saved under [key]: with a capital, also one that was saved without. */
    private fun label(key: String) = preferences.getString(key, null)?.capitalized()

    private fun labelPrefix(set: Int) = "labels.$set."

    private fun namePrefix(set: Int) = "names.$set."

    private fun isKnown(widget: Int) = preferences.contains(prefix(widget) + LABEL_SET)

    private fun labelSet(widget: Int) = preferences.getInt(prefix(widget) + LABEL_SET, 0)

    private fun newSet(): Int {
        val set = preferences.getInt(NEXT_LABEL_SET, 1)
        preferences.edit().putInt(NEXT_LABEL_SET, set + 1).apply()
        return set
    }

    /** Saves the start of a [widget] that has nothing saved: the template's settings and no labels. */
    private fun ensure(widget: Int) {
        if (isKnown(widget)) return
        val editor = preferences.edit()
        write(editor, prefix(widget), read(""))
        val set = newSet()
        // An empty name is a removed label: your own calendars start without "me". Widgets from before have no
        // name saved, so theirs keep it
        editor.putString(namePrefix(set) + ME_NAME, "")
        editor.putInt(prefix(widget) + LABEL_SET, set).apply()
    }

    private fun dropUnusedSets() {
        val used = preferences.all.filterKeys { it.endsWith(".$LABEL_SET") }.values.toSet()
        val editor = preferences.edit()
        preferences.all.keys
            .filter { (it.startsWith("labels.") || it.startsWith("names.")) && it.split('.')[1].toInt() !in used }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    private fun read(prefix: String) = WidgetSettings(
        calendars = preferences.getStringSet(prefix + CALENDARS, null).orEmpty().map { it.toLong() }.toSet(),
        look = Look(
            WidgetStyle.entries.firstOrNull { it.name == preferences.getString(prefix + STYLE, null) }
                ?: WidgetStyle.SYNTH,
            preferences.getInt(prefix + BACKGROUND, BACKGROUND_RANGE.start),
            preferences.getInt(prefix + SPACE_PERCENT, SPACE.start),
            preferences.getInt(prefix + DAY_SPACE_PERCENT, DAY_SPACE.start),
            preferences.getInt(prefix + EVENT_TEXT_PERCENT, EVENT_TEXT.start),
            preferences.getInt(prefix + DATE_TEXT_PERCENT, DATE_TEXT.start),
        ),
        days = preferences.getInt(prefix + DAYS, DAYS_AHEAD),
        time = TimeSetting(
            preferences.getBoolean(prefix + TIME_AUTOMATIC, true),
            preferences.getBoolean(prefix + TIME_START, true),
            preferences.getBoolean(prefix + TIME_END, true),
            preferences.getBoolean(prefix + TIME_LEFT, true),
            preferences.getBoolean(prefix + TIME_RIGHT, false),
            preferences.getBoolean(prefix + TIME_LENGTH, false),
        ),
        location = preferences.getBoolean(prefix + LOCATION, true),
        ended = preferences.getBoolean(prefix + ENDED, false),
        allDay = preferences.getBoolean(prefix + ALL_DAY, true),
        invites = preferences.getBoolean(prefix + INVITES, true),
    )

    /** Puts [settings] under [prefix], without those that are the same as in [unchanged]. */
    private fun write(
        editor: SharedPreferences.Editor,
        prefix: String,
        settings: WidgetSettings,
        unchanged: WidgetSettings? = null,
    ) {
        fun <T> changed(value: (WidgetSettings) -> T) = unchanged == null || value(unchanged) != value(settings)

        if (changed { it.calendars }) {
            editor.putStringSet(prefix + CALENDARS, settings.calendars.map { it.toString() }.toSet())
        }
        if (changed { it.look.style }) editor.putString(prefix + STYLE, settings.look.style.name)
        if (changed { it.look.background }) editor.putInt(prefix + BACKGROUND, settings.look.background)
        if (changed { it.look.space }) editor.putInt(prefix + SPACE_PERCENT, settings.look.space)
        if (changed { it.look.daySpace }) editor.putInt(prefix + DAY_SPACE_PERCENT, settings.look.daySpace)
        if (changed { it.look.eventText }) editor.putInt(prefix + EVENT_TEXT_PERCENT, settings.look.eventText)
        if (changed { it.look.dateText }) editor.putInt(prefix + DATE_TEXT_PERCENT, settings.look.dateText)
        if (changed { it.days }) editor.putInt(prefix + DAYS, settings.days)
        if (changed { it.time.automatic }) editor.putBoolean(prefix + TIME_AUTOMATIC, settings.time.automatic)
        if (changed { it.time.start }) editor.putBoolean(prefix + TIME_START, settings.time.start)
        if (changed { it.time.end }) editor.putBoolean(prefix + TIME_END, settings.time.end)
        if (changed { it.time.left }) editor.putBoolean(prefix + TIME_LEFT, settings.time.left)
        if (changed { it.time.right }) editor.putBoolean(prefix + TIME_RIGHT, settings.time.right)
        if (changed { it.time.length }) editor.putBoolean(prefix + TIME_LENGTH, settings.time.length)
        if (changed { it.location }) editor.putBoolean(prefix + LOCATION, settings.location)
        if (changed { it.ended }) editor.putBoolean(prefix + ENDED, settings.ended)
        if (changed { it.allDay }) editor.putBoolean(prefix + ALL_DAY, settings.allDay)
        if (changed { it.invites }) editor.putBoolean(prefix + INVITES, settings.invites)
    }
}
