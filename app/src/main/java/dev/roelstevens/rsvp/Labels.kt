package dev.roelstevens.rsvp

// The labels of calendars and the filter on them. Plain Kotlin, so unit tests can run it without a phone.

/** The label that a calendar of your own starts with. */
const val ME = "me"

/** A label that the Edit screen always offers. */
const val WORK = "work"

/** The choice that filters nothing, so no label can have this name. */
const val ALL = "all"

/** The longest label, in characters. */
const val MAX_LABEL = 8

/**
 * Returns a calendar's labels: the ones picked under any of its IDs, or "me" for a calendar of your own that
 * nothing was picked for. [picked] has a calendar only after its labels were changed, so a label taken off
 * stays off.
 */
fun labelsOf(calendar: PhoneCalendar, picked: Map<Long, Set<String>>): Set<String> {
    val saved = calendar.ids.mapNotNull { picked[it] }
    return when {
        saved.isNotEmpty() -> saved.flatten().toSet()
        calendar.owned -> setOf(ME)
        else -> emptySet()
    }
}

/** Returns [labels] with "me" first, then by name. */
fun sortedLabels(labels: Collection<String>): List<String> =
    labels.distinct().sortedWith(compareBy<String> { it != ME }.thenBy(String.CASE_INSENSITIVE_ORDER) { it })

/**
 * Returns [input] as a label: trimmed, and as an earlier one in [known] spells it, or "me" in lower case. Null
 * when it is empty, longer than 8 characters or "all".
 */
fun normalizeLabel(input: String, known: Collection<String>): String? {
    val label = input.trim()
    if (label.isEmpty() || label.codePointCount(0, label.length) > MAX_LABEL) return null
    if (label.equals(ALL, ignoreCase = true)) return null
    return (listOf(ME) + known).firstOrNull { it.equals(label, ignoreCase = true) } ?: label
}

/**
 * The filter of a widget: every label a calendar on the phone has ([choices]), the one that is on ([shown],
 * null for all), and the labels the widget's own button steps through ([stepped]): only those of ticked
 * calendars.
 */
data class Filter(val choices: List<String>, val shown: String?, val stepped: List<String> = choices) {
    /**
     * The choice after the one that is on: all, then each stepped label, then all again.
     * A shown label that is not in the list, or none, goes to the first.
     */
    val next: String? get() = stepped.getOrNull(stepped.indexOf(shown) + 1)
}

/**
 * Returns the filter over the [ticked] calendars, with the labels [picked] for them: every label a calendar
 * on the phone has, with [saved] on when some calendar has it. The widget's button steps only through the
 * labels of ticked calendars. A saved label that no calendar has counts as all.
 */
fun filterOf(
    calendars: List<PhoneCalendar>,
    ticked: Set<Long>,
    picked: Map<Long, Set<String>>,
    saved: String?,
): Filter {
    val choices = sortedLabels(calendars.flatMap { labelsOf(it, picked) })
    val stepped = sortedLabels(calendars.filter { it.tickedIn(ticked) }.flatMap { labelsOf(it, picked) })
    return Filter(choices, saved?.takeIf { it in choices }, stepped)
}

/** Returns the ticked calendars that the [filter] lets through, by the ID that stays: never a copy's. */
fun shownCalendars(
    calendars: List<PhoneCalendar>,
    ticked: Set<Long>,
    picked: Map<Long, Set<String>>,
    filter: Filter,
): Set<Long> {
    val label = filter.shown
    return calendars.filter { it.tickedIn(ticked) && (label == null || label in labelsOf(it, picked)) }
        .map { it.id }.toSet()
}
