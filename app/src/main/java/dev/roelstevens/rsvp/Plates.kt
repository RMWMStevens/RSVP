package dev.roelstevens.rsvp

import java.util.Locale

// What differs between the styles in which every text stands on a plate of its own. Their colours are
// resources, so that the home screen can follow the phone's theme and wallpaper.

/** The colours of a style, each a resource of `widget_colors.xml`. "Later" is for an event of a later day. */
class Colors(
    val bg: Int,
    val title: Int,
    val titleLater: Int,
    val detail: Int,
    val detailLater: Int,
    val date: Int,
    val icon: Int,
    val head: Int,
    val buttonText: Int,
    val nowFill: Int,
    val nowText: Int,
    val nowFillLater: Int,
    val nowTextLater: Int,
)

/**
 * The drawables of an event's card, for today and for a later day. [tintToday] and [tintLater] colour a white
 * one, else 0.
 */
class Cards(val today: Int, val later: Int, val tintToday: Int = 0, val tintLater: Int = 0)

/** Space in dp around or in a view: from the start, the top, the end and the bottom. */
data class Space(val start: Float, val top: Float, val end: Float, val bottom: Float) {
    constructor(side: Float, ends: Float) : this(side, ends, side, ends)
}

/**
 * The bar in the event's colour, [width] dp wide ([narrowWidth] in a narrow row), [gap] dp from the text and
 * [start] dp from the card's padding. [edgeLater] is its outline on a later day's card. It is [inset] dp shorter
 * than the texts at each end, or as high as the card with [fullHeight].
 */
class Bar(
    val fill: Int,
    val edge: Int,
    val width: Float,
    val gap: Float,
    val edgeLater: Int = edge,
    val narrowWidth: Float = width,
    val narrowGap: Float = gap,
    val start: Float = 0f,
    val inset: Float = 0f,
    val fullHeight: Boolean = false,
)

/** How a style writes its date and headings. */
enum class DateKind {
    /** An image in Chakra Petch with a gradient. */
    GRADIENT,

    /** An image of a departures board, a flap per word. */
    FLAPS,

    /** Text on the style's plate. */
    TEXT,

    /** Large light text in lowercase, without commas, on a flat bar. */
    BAR,
}

enum class HeadingCase { AS_WRITTEN, UPPER, LOWER }

/** Returns [date] as a date of this kind is written, in [locale]'s casing. */
fun DateKind.written(date: String, locale: Locale): String = when (this) {
    DateKind.BAR -> date.replace(",", "").lowercase(locale)
    DateKind.FLAPS -> date.replace(",", "").uppercase(locale)
    DateKind.GRADIENT, DateKind.TEXT -> date
}

fun HeadingCase.written(heading: String, locale: Locale): String = when (this) {
    HeadingCase.AS_WRITTEN -> heading
    HeadingCase.UPPER -> heading.uppercase(locale)
    HeadingCase.LOWER -> heading.lowercase(locale)
}

class Plates(
    val colors: Colors,
    val cards: Cards,
    val bar: Bar?,
    /** Room in a card at its start, top, end and bottom. */
    val cardPadding: Space,
    /** Room around a card in its row. */
    val rowGap: Space,
    val shortCardPadding: Space,
    val shortMinHeight: Int,
    val dateKind: DateKind,
    val datePlate: Int,
    val headPlate: Int,
    val headPadding: Space,
    val headCase: HeadingCase,
    val buttonPlate: Int,
    val refreshPlate: Int,
    val messagePlate: Int,
    /** The tint of [messagePlate], else 0. */
    val messageTint: Int = 0,
    /** The font families of titles, times and headings, as Android names them. */
    val titleFont: String,
    val titleBold: Boolean = false,
    val textFont: String = "sans-serif",
    val headFont: String = "sans-serif-medium",
    val dateSp: Float = 23f,
    val headSp: Float = 12f,
    val narrowHeadSp: Float = headSp,
    /** Whether the time stands in a stub in the event's colour: then there is no bar. */
    val stub: Boolean = false,
    /** Whether the time stands beside the title when there is room. */
    val beside: Boolean = false,
    /** Whether the events of one day join into a group, with round outer corners. */
    val grouped: Boolean = false,
    /** The background image. It is tinted with [Colors.bg]. */
    val background: Int = R.drawable.soft_background,
    val refreshIcon: Int = R.drawable.refresh,
    /** An image over today's card, else 0. */
    val todayEdge: Int = 0,
    /** How far the refresh icon stands above the middle of its plate, in dp. */
    val iconLift: Float = 0f,
    /** A heading's padding in a narrow widget. */
    val narrowHeadPadding: Space = headPadding,
)

private val SUNSET_COLORS = Colors(
    bg = R.color.sunset_bg,
    title = R.color.sunset_title, titleLater = R.color.sunset_title_later,
    detail = R.color.sunset_detail, detailLater = R.color.sunset_detail_later,
    date = R.color.sunset_date, icon = R.color.sunset_icon,
    head = R.color.sunset_head, buttonText = R.color.sunset_button_text,
    nowFill = R.color.sunset_now_fill, nowText = R.color.sunset_now_text,
    nowFillLater = R.color.sunset_now_fill_later, nowTextLater = R.color.sunset_now_text_later,
)

private val TICKET_COLORS = Colors(
    bg = R.color.ticket_bg,
    title = R.color.ticket_title, titleLater = R.color.ticket_title_later,
    detail = R.color.ticket_detail, detailLater = R.color.ticket_detail_later,
    date = R.color.ticket_date, icon = R.color.ticket_icon,
    head = R.color.ticket_head, buttonText = R.color.ticket_button_text,
    nowFill = R.color.ticket_now_fill, nowText = R.color.ticket_now_text,
    nowFillLater = R.color.ticket_now_fill_later, nowTextLater = R.color.ticket_now_text_later,
)

private val BOARD_COLORS = Colors(
    bg = R.color.board_bg,
    title = R.color.board_title, titleLater = R.color.board_title_later,
    detail = R.color.board_detail, detailLater = R.color.board_detail_later,
    date = R.color.board_date, icon = R.color.board_icon,
    head = R.color.board_head, buttonText = R.color.board_button_text,
    nowFill = R.color.board_now_fill, nowText = R.color.board_now_text,
    nowFillLater = R.color.board_now_fill_later, nowTextLater = R.color.board_now_text_later,
)

private val MATERIAL_COLORS = Colors(
    bg = R.color.material_bg,
    title = R.color.material_title, titleLater = R.color.material_title_later,
    detail = R.color.material_detail, detailLater = R.color.material_detail_later,
    date = R.color.material_date, icon = R.color.material_icon,
    head = R.color.material_head, buttonText = R.color.material_button_text,
    nowFill = R.color.material_now_fill, nowText = R.color.material_now_text,
    nowFillLater = R.color.material_now_fill_later, nowTextLater = R.color.material_now_text_later,
)

private val METRO_COLORS = Colors(
    bg = R.color.metro_bg,
    title = R.color.metro_title, titleLater = R.color.metro_title_later,
    detail = R.color.metro_detail, detailLater = R.color.metro_detail_later,
    date = R.color.metro_date, icon = R.color.metro_icon,
    head = R.color.metro_head, buttonText = R.color.metro_button_text,
    nowFill = R.color.metro_now_fill, nowText = R.color.metro_now_text,
    nowFillLater = R.color.metro_now_fill_later, nowTextLater = R.color.metro_now_text_later,
)

/** Sunset's date, from the top of its letters to their foot. */
val SUNSET_DATE = intArrayOf(0xFFFFE08A.toInt(), 0xFFFFAD6B.toInt(), 0xFFFF8FC4.toInt())

val SUNSET_PLATES = Plates(
    colors = SUNSET_COLORS,
    cards = Cards(R.drawable.card_sunset, R.drawable.card_sunset_later),
    bar = Bar(R.drawable.bar_sunset, R.drawable.bar_sunset_edge, width = 4f, gap = 12f, narrowGap = 8f),
    cardPadding = Space(12f, 8f, 14f, 8f),
    rowGap = Space(10f, 5f),
    shortCardPadding = Space(12f, 4f),
    shortMinHeight = 38,
    dateKind = DateKind.GRADIENT,
    datePlate = R.drawable.plate_sunset_date,
    headPlate = R.drawable.plate_sunset_head,
    headPadding = Space(10f, 5f),
    headCase = HeadingCase.UPPER,
    buttonPlate = R.drawable.button_sunset,
    refreshPlate = R.drawable.sunset_sun,
    messagePlate = R.drawable.card_sunset,
    titleFont = "sans-serif-medium",
    todayEdge = R.drawable.sunset_edge,
    // Above the sun's cuts
    iconLift = 10f,
)

val TICKET_PLATES = Plates(
    colors = TICKET_COLORS,
    // The paper of the ticket, tinted
    cards = Cards(R.drawable.ticket_paper, R.drawable.ticket_paper, R.color.ticket_card, R.color.ticket_later),
    bar = null,
    // Room above and below the texts on the paper only: the stub fills the card's height
    cardPadding = Space(0f, 8f),
    rowGap = Space(10f, 5f),
    shortCardPadding = Space(0f, 4f),
    shortMinHeight = 38,
    dateKind = DateKind.TEXT,
    datePlate = R.drawable.ticket_date,
    headPlate = R.drawable.plate_ticket_head,
    headPadding = Space(10f, 4f),
    headCase = HeadingCase.AS_WRITTEN,
    buttonPlate = R.drawable.button_ticket,
    refreshPlate = R.drawable.plate_ticket_refresh,
    messagePlate = R.drawable.card_material_middle,
    messageTint = R.color.ticket_card,
    titleFont = "serif",
    titleBold = true,
    stub = true,
    beside = true,
)

val BOARD_PLATES = Plates(
    colors = BOARD_COLORS,
    cards = Cards(R.drawable.card_board, R.drawable.card_board_later),
    bar = Bar(R.drawable.bar_board, R.drawable.bar_board_edge, width = 10f, gap = 10f, start = 2f, fullHeight = true),
    cardPadding = Space(10f, 8f, 14f, 8f),
    rowGap = Space(10f, 5f),
    shortCardPadding = Space(10f, 4f, 12f, 4f),
    shortMinHeight = 38,
    dateKind = DateKind.FLAPS,
    datePlate = 0,
    headPlate = R.drawable.plate_board_head,
    headPadding = Space(10f, 4f),
    headCase = HeadingCase.UPPER,
    buttonPlate = R.drawable.button_board,
    refreshPlate = R.drawable.plate_board_refresh,
    messagePlate = R.drawable.card_board,
    titleFont = "sans-serif-condensed-medium",
    textFont = "sans-serif-condensed",
    headFont = "sans-serif-condensed-medium",
    beside = true,
)

val MATERIAL_PLATES = Plates(
    colors = MATERIAL_COLORS,
    cards = Cards(
        R.drawable.card_material_single, R.drawable.card_material_single,
        R.color.material_card, R.color.material_later,
    ),
    bar = Bar(R.drawable.bar_material, R.drawable.bar_material_edge, width = 6f, gap = 12f, narrowGap = 8f, inset = 3f),
    cardPadding = Space(16f, 8f, 14f, 8f),
    rowGap = Space(10f, 1.5f),
    shortCardPadding = Space(16f, 4f, 12f, 4f),
    shortMinHeight = 45,
    dateKind = DateKind.TEXT,
    datePlate = R.drawable.plate_material_date,
    headPlate = R.drawable.plate_material_head,
    headPadding = Space(12f, 4f),
    headCase = HeadingCase.AS_WRITTEN,
    buttonPlate = R.drawable.button_material,
    refreshPlate = R.drawable.plate_material_refresh,
    messagePlate = R.drawable.card_material_single,
    messageTint = R.color.material_card,
    titleFont = "sans-serif-medium",
    grouped = true,
)

val METRO_PLATES = Plates(
    colors = METRO_COLORS,
    cards = Cards(R.drawable.card_metro, R.drawable.card_metro_later),
    bar = Bar(
        R.drawable.white, R.drawable.bar_metro_edge, width = 9f, gap = 11f,
        edgeLater = R.drawable.bar_metro_edge_later, narrowWidth = 7f, narrowGap = 7f, fullHeight = true,
    ),
    cardPadding = Space(0f, 7f, 14f, 8f),
    rowGap = Space(10f, 2f),
    shortCardPadding = Space(0f, 4f, 14f, 4f),
    shortMinHeight = 44,
    dateKind = DateKind.BAR,
    datePlate = 0,
    headPlate = R.drawable.plate_metro,
    headPadding = Space(20f, 2f, 14f, 4f),
    narrowHeadPadding = Space(14f, 2f, 8f, 4f),
    headCase = HeadingCase.LOWER,
    buttonPlate = R.drawable.button_metro,
    refreshPlate = 0,
    messagePlate = R.drawable.card_metro,
    titleFont = "sans-serif",
    headFont = "sans-serif-light",
    dateSp = 34f,
    headSp = 20f,
    narrowHeadSp = 18f,
    background = R.drawable.white,
    refreshIcon = R.drawable.refresh_thin,
)
