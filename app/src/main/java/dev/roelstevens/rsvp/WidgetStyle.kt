package dev.roelstevens.rsvp

import kotlin.math.pow

// How each style looks. Plain Kotlin with ARGB colours, so a unit test can calculate the contrast of what
// the widget draws. The styles with plates are in Plates.kt.

/**
 * The background colour of the styles without plates, at the opacity of the background setting. The soft
 * image and both widgets' previews in res have it too.
 */
const val BACKGROUND_COLOR = 0xFF0A0818.toInt()

/** The background setting, in percent. */
const val MAX_BACKGROUND = 95
const val BACKGROUND_STEP = 5

/** Below this background, in percent, the text of a style without plates has a dark shadow. */
const val SHADOW_BELOW = 65

const val TEXT = 0xFFFFFFFF.toInt()

/** The time and location of an event of a later day. */
const val TEXT_SOFT = 0xD9FFFFFF.toInt()
const val HEADING_TEXT = 0xDBFFFFFF.toInt()

/** The text of the "Now" label. */
const val NOW_TEXT = BACKGROUND_COLOR

/** The cyan light around a drawn date. */
const val DATE_HALO = 0x5900E5FF

private const val CYAN = 0xFF7FF6FF.toInt()

/** The bar in the event's colour at the start of a card. */
enum class Pill { NONE, PLAIN, GLOWING }

enum class WidgetStyle(
    /** The date and the day headings are images in Chakra Petch, the date with a halo. */
    val drawnText: Boolean,
    /** A glowing border in the event's colour around each card. */
    val glow: Boolean,
    val pill: Pill,
    val headerLine: Boolean,
    /** The colour of the line under a day heading, 0 for no line. */
    val headingLine: Int,
    /** The white of today's card and of a later day's card, in percent. */
    private val todayWhite: Int,
    val cardOther: Int,
    /** The colour behind the "Now" label. */
    val nowFill: Int,
    /** For a style with every text on a plate of its own: then the values above are not used. */
    val plates: Plates? = null,
) {
    SYNTH(
        drawnText = true,
        glow = true,
        pill = Pill.GLOWING,
        headerLine = true,
        headingLine = 0x4D00E5FF,
        todayWhite = 12,
        cardOther = 3,
        nowFill = CYAN,
    ),
    CLEAN(
        drawnText = true,
        glow = true,
        pill = Pill.NONE,
        headerLine = false,
        headingLine = 0x38FFFFFF,
        todayWhite = 12,
        cardOther = 3,
        nowFill = CYAN,
    ),
    CLASSIC(
        drawnText = false,
        glow = false,
        pill = Pill.PLAIN,
        headerLine = false,
        headingLine = 0,
        todayWhite = 28,
        cardOther = 2,
        nowFill = 0xE6FFFFFF.toInt(),
    ),
    SUNSET(SUNSET_PLATES),
    TICKET(TICKET_PLATES),
    BOARD(BOARD_PLATES),
    MATERIAL(MATERIAL_PLATES),
    METRO(METRO_PLATES),
    ;

    constructor(plates: Plates) : this(
        drawnText = false,
        glow = false,
        pill = Pill.NONE,
        headerLine = false,
        headingLine = 0,
        todayWhite = 0,
        cardOther = 0,
        nowFill = 0,
        plates = plates,
    )

    /**
     * Returns the white of today's card, in percent. Classic's light card takes less from 65 up to 78%
     * background: else white text on it has too little contrast on a white wallpaper.
     */
    fun cardToday(background: Int): Int =
        if (this == CLASSIC && background >= SHADOW_BELOW) minOf(todayWhite, background - 51) else todayWhite
}

/** The two settings of the look. */
data class Look(val style: WidgetStyle, val background: Int)

fun hasShadow(background: Int): Boolean = background < SHADOW_BELOW

/** Returns the colour of an event's time and location, on today's card or a later day's. */
fun detailColor(today: Boolean): Int = if (today) TEXT else TEXT_SOFT

/** Returns a percentage as an alpha value of 0 to 255. */
fun alphaOf(percent: Int): Int = (percent * 255 + 50) / 100

/** Returns white at [percent] opacity. */
fun white(percent: Int): Int = (alphaOf(percent) shl 24) or 0xFFFFFF

private fun linear(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

/** Returns the WCAG relative luminance of [color], without its alpha. */
fun luminance(color: Int): Double =
    0.2126 * linear((color shr 16) and 0xFF) + 0.7152 * linear((color shr 8) and 0xFF) +
        0.0722 * linear(color and 0xFF)

/** Returns pure black or white, whichever has more contrast on [color]: one of them has at least 4.5:1. */
fun onColor(color: Int): Int {
    val light = luminance(color)
    return if ((light + 0.05) / 0.05 >= 1.05 / (light + 0.05)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
}
