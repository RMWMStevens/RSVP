package dev.roelstevens.rsvp

// The labels of calendars and the filter on them. Plain Kotlin, so unit tests can run it without a phone.

/** What the label that your own calendars start with is called, until it is renamed or removed. */
const val ME = "Me"

/** The choice that filters nothing, so no label can have this name. */
const val ALL = "All"

/** The longest label, in characters. */
const val MAX_LABEL = 8

/** Returns [this] with a capital at its start, as every label and the name of "All" have it. */
fun String.capitalized(): String = replaceFirstChar { it.titlecaseChar() }

/**
 * What a set of labels calls "me" and "all". A "me" that was removed is null. [all] is the own name for "all",
 * null without one.
 */
data class LabelNames(val me: String? = ME, val all: String? = null)

/**
 * Returns a calendar's labels: the ones picked under any of its IDs, or [me] for a calendar of your own that
 * nothing was picked for. [picked] has a calendar only after its labels were changed, so a label taken off
 * stays off.
 */
fun labelsOf(calendar: PhoneCalendar, picked: Map<Long, Set<String>>, me: String?): Set<String> {
    val saved = calendar.ids.mapNotNull { picked[it] }
    return when {
        saved.isNotEmpty() -> saved.flatten().toSet()
        calendar.owned -> setOfNotNull(me)
        else -> emptySet()
    }
}

/** Returns [labels] with [me] first, then by name. */
fun sortedLabels(labels: Collection<String>, me: String?): List<String> =
    labels.distinct().sortedWith(compareBy<String> { it != me }.thenBy(String.CASE_INSENSITIVE_ORDER) { it })

/** Returns every label that one of [calendars] has, [me] first: what Show and the label dialog list. */
fun labelsInUse(calendars: List<PhoneCalendar>, picked: Map<Long, Set<String>>, me: String?): List<String> =
    sortedLabels(calendars.flatMap { labelsOf(it, picked, me) }, me)

/** Why a name can't be used. */
enum class NameFault { LENGTH, TAKEN }

private fun fits(name: String) = name.isNotEmpty() && name.codePointCount(0, name.length) <= MAX_LABEL

private fun Collection<String>.has(name: String) = any { it.equals(name, ignoreCase = true) }

/**
 * Returns why [name] can't be a label's new name, null when it can. Taken are "all", [all] (the own name for
 * it) and [others], the set's labels without the one that is renamed.
 */
fun labelFault(name: String, others: Collection<String>, all: String?): NameFault? = when {
    !fits(name) -> NameFault.LENGTH
    (listOfNotNull(ALL, all) + others).has(name) -> NameFault.TAKEN
    else -> null
}

/** Returns the own name for "all" that [input] asks for: null, so "all" again, when it is empty or "all". */
fun ownAllName(input: String): String? = input.trim().capitalized().takeUnless { it.isEmpty() || it == ALL }

/** Returns why [name] can't be the own name for "all", null when it can: [labels] are taken, "All" is not. */
fun allNameFault(name: String?, labels: Collection<String>): NameFault? = when {
    name == null -> null
    !fits(name) -> NameFault.LENGTH
    labels.has(name) -> NameFault.TAKEN
    else -> null
}

/** Returns [input] as a label: trimmed, with a capital, and as an earlier one in [known] spells it. */
fun normalizeLabel(input: String, known: Collection<String>): String {
    val label = input.trim().capitalized()
    return known.firstOrNull { it.equals(label, ignoreCase = true) } ?: label
}

/**
 * The filter of a widget: every label a calendar on the phone has ([choices]), the one that is on ([shown],
 * null for all), and the labels the widget's own button steps through ([stepped]): only those of ticked
 * calendars. [names] are those of its set of labels.
 */
data class Filter(
    val choices: List<String>,
    val shown: String?,
    val stepped: List<String> = choices,
    val names: LabelNames = LabelNames(),
) {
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
    names: LabelNames,
): Filter {
    val choices = labelsInUse(calendars, picked, names.me)
    val stepped = labelsInUse(calendars.filter { it.tickedIn(ticked) }, picked, names.me)
    return Filter(choices, saved?.takeIf { it in choices }, stepped, names)
}

/** Returns the ticked calendars that the [filter] lets through, by the ID that stays: never a copy's. */
fun shownCalendars(
    calendars: List<PhoneCalendar>,
    ticked: Set<Long>,
    picked: Map<Long, Set<String>>,
    filter: Filter,
): Set<Long> {
    val label = filter.shown
    return calendars.filter { it.tickedIn(ticked) && (label == null || label in labelsOf(it, picked, filter.names.me)) }
        .map { it.id }.toSet()
}
