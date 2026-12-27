package dev.roelstevens.rsvp

import kotlin.math.pow

// How each style looks. Plain Kotlin with ARGB colours, so a unit test can calculate the contrast of what
// the widget draws; only the line under the top bar is an image from res. The styles with plates are in
// Plates.kt.

/**
 * The default background colour of the styles without plates, at the opacity of the background setting.
 * RSVP has its own; the soft image and both widgets' previews in res have this one too.
 */
const val BACKGROUND_COLOR = 0xFF0A0818.toInt()

/** The most of the background setting, in percent. */
const val MAX_BACKGROUND = 95

/** Below this background, in percent, the text of a style without plates has a dark shadow. */
const val SHADOW_BELOW = 65

const val TEXT = 0xFFFFFFFF.toInt()

/** The time and location of an event of a later day. */
const val TEXT_SOFT = 0xD9FFFFFF.toInt()
const val HEADING_TEXT = 0xDBFFFFFF.toInt()

/** The default text of the "Now" label, on the fill of a style without plates; RSVP has its own. */
const val NOW_TEXT = BACKGROUND_COLOR

/** The cyan light around a drawn date. */
private const val DATE_HALO = 0x5900E5FF
private const val DATE_HALO_WEAK = 0x3800E5FF

/** The orange light around a drawn date in the RSVP style, in the logo's colours. */
private const val LOGO_HALO = 0x59FF7A40
private const val LOGO_HALO_WEAK = 0x38FF7A40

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
    /**
     * From [SHADOW_BELOW] up, today's card takes at most the background minus this many percent, so that
     * white text keeps 4.5:1 on a white wallpaper.
     */
    private val todayMargin: Int = 0,
    /** The colour behind the "Now" label. */
    val nowFill: Int,
    /** The background colour, which the soft image is tinted with. */
    val backgroundColor: Int = BACKGROUND_COLOR,
    /** The text of the "Now" label, on [nowFill]. */
    val nowText: Int = NOW_TEXT,
    /** The light around a drawn date, with the text shadow and without it. */
    val halo: Int = DATE_HALO,
    val haloWeak: Int = DATE_HALO_WEAK,
    /** The image of the line under the top bar. */
    val headerLineImage: Int = R.drawable.header_line,
    /** For a style with every text on a plate of its own: then the values above are not used. */
    val plates: Plates? = null,
    /**
     * Every text is an image in Chakra Petch, also an event's, the label button and a message: a home screen
     * does not load an app's own font.
     */
    val ownFont: Boolean = false,
) {
    /** Synth in the logo's colours: the line, the date's glow, the day lines and the "Now" label orange. */
    RSVP(
        drawnText = true,
        glow = true,
        pill = Pill.GLOWING,
        headerLine = true,
        headingLine = 0x73FFA24A,
        todayWhite = 24,
        todayMargin = 53,
        cardOther = 3,
        nowFill = 0xFFFFA24A.toInt(),
        // Darker than the logo's navy: navy gives 4.12:1 on today's card at 65% on a white wallpaper,
        // this 4.53:1 (calculated)
        backgroundColor = 0xFF081024.toInt(),
        nowText = 0xFF0D1C3D.toInt(),
        halo = LOGO_HALO,
        haloWeak = LOGO_HALO_WEAK,
        headerLineImage = R.drawable.header_line_logo,
        ownFont = true,
    ),
    SYNTH(
        drawnText = true,
        glow = true,
        pill = Pill.GLOWING,
        headerLine = true,
        headingLine = 0x4D00E5FF,
        todayWhite = 24,
        todayMargin = 51,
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
        todayMargin = 51,
        cardOther = 2,
        nowFill = 0xE6FFFFFF.toInt(),
    ),
    SUNSET(SUNSET_PLATES),
    TICKET(TICKET_PLATES),
    BOARD(BOARD_PLATES),
    MATERIAL(MATERIAL_PLATES),
    METRO(METRO_PLATES),
    ;

    /** The style's name, in the settings and on the app screen. */
    val title: Int
        get() = when (this) {
            RSVP -> R.string.style_rsvp
            SYNTH -> R.string.style_synth
            CLASSIC -> R.string.style_classic
            SUNSET -> R.string.style_sunset
            TICKET -> R.string.style_ticket
            BOARD -> R.string.style_board
            MATERIAL -> R.string.style_material
            METRO -> R.string.style_metro
        }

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
     * Returns the white of today's card, in percent. From [SHADOW_BELOW] up it is at most the background
     * minus [todayMargin]: else white text on it has too little contrast on a white wallpaper.
     */
    fun cardToday(background: Int): Int =
        if (background >= SHADOW_BELOW) minOf(todayWhite, background - todayMargin) else todayWhite

    /** Returns the light around a drawn date. Without the text shadow it is weaker, or a small date reads badly. */
    fun dateHalo(background: Int): Int = if (hasShadow(background)) halo else haloWeak
}

/** A slider's range in percent: its least, its most, its step and where a widget starts. */
class Percent(val min: Int, val max: Int, val step: Int, val start: Int)

val BACKGROUND_RANGE = Percent(min = 0, max = MAX_BACKGROUND, step = 5, start = 0)

/** The space around and in an event's card. */
val SPACE = Percent(min = 20, max = 140, step = 10, start = 60)

/** The space above a day heading. */
val DAY_SPACE = Percent(min = 20, max = 140, step = 10, start = 40)
val EVENT_TEXT = Percent(min = 80, max = 130, step = 5, start = 100)
val DATE_TEXT = Percent(min = 60, max = 130, step = 5, start = 80)

/** The settings of the look. */
data class Look(
    val style: WidgetStyle,
    val background: Int,
    val space: Int = SPACE.start,
    val daySpace: Int = DAY_SPACE.start,
    val eventText: Int = EVENT_TEXT.start,
    val dateText: Int = DATE_TEXT.start,
) {
    /** Returns how much larger than 100% an event's texts are with the phone's [fontScale]. */
    fun textScale(fontScale: Float): Float = fontScale * eventText / 100
}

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
