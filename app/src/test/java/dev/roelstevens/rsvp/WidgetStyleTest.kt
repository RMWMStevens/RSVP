package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * WCAG 2.2 contrast of the styles, calculated from the same table the widget draws from. Which plate is behind a
 * text is listed here by hand: keep it the same as the drawables.
 */
class WidgetStyleTest {

    private class Rgb(val r: Double, val g: Double, val b: Double)

    private val white = Rgb(1.0, 1.0, 1.0)
    private val black = Rgb(0.0, 0.0, 0.0)

    /** Returns [color] with its alpha, drawn over [below]. */
    private fun over(color: Int, below: Rgb): Rgb {
        val alpha = (color ushr 24) / 255.0
        fun mix(shift: Int, under: Double) = alpha * ((color shr shift) and 0xFF) / 255.0 + (1 - alpha) * under
        return Rgb(mix(16, below.r), mix(8, below.g), mix(0, below.b))
    }

    private fun luminance(color: Rgb): Double {
        fun linear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * linear(color.r) + 0.7152 * linear(color.g) + 0.0722 * linear(color.b)
    }

    /** Returns the contrast of a text of [color] on [ground]. */
    private fun contrast(color: Int, ground: Rgb): Double {
        val (high, low) = listOf(luminance(over(color, ground)), luminance(ground)).sortedDescending()
        return (high + 0.05) / (low + 0.05)
    }

    @Test
    fun hasShadow_below65PercentBackground_isTrueOnlyThere() {
        assertTrue(hasShadow(0))
        assertTrue(hasShadow(64))
        assertFalse(hasShadow(65))
        assertFalse(hasShadow(MAX_BACKGROUND))
    }

    @Test
    fun written_metroDateAndHeading_isLowercaseWithoutCommaInTheLanguage() {
        val dutch = Locale.forLanguageTag("nl-NL")

        assertEquals("wo 30 aug", DateKind.BAR.written("Wo, 30 aug", dutch))
        assertEquals("wed 30 aug", DateKind.BAR.written("Wed, 30 Aug", Locale.UK))
        assertEquals("vandaag", HeadingCase.LOWER.written("Vandaag", dutch))
        assertEquals("today", HeadingCase.LOWER.written("Today", Locale.UK))
        assertEquals(DateKind.BAR to HeadingCase.LOWER, METRO_PLATES.dateKind to METRO_PLATES.headCase)
    }

    @Test
    fun written_boardDateAndHeading_isInCapitalsAndTheDateWithoutComma() {
        val dutch = Locale.forLanguageTag("nl-NL")

        assertEquals("WO 30 AUG", DateKind.FLAPS.written("Wo, 30 aug", dutch))
        assertEquals("VANDAAG", HeadingCase.UPPER.written("Vandaag", dutch))
    }

    @Test
    fun cardToday_classicFrom65To78Percent_isLessWhite() {
        val cards = listOf(0, 64, 65, 70, 78, 79, 95).map { WidgetStyle.CLASSIC.cardToday(it) }

        assertEquals(listOf(28, 28, 14, 19, 27, 28, 28), cards)
    }

    @Test
    fun cardToday_synthAndRsvpFrom65Percent_isLessWhite() {
        val backgrounds = listOf(0, 64, 65, 70, 75, 77, 95)

        assertEquals(listOf(24, 24, 14, 19, 24, 24, 24), backgrounds.map { WidgetStyle.SYNTH.cardToday(it) })
        assertEquals(listOf(24, 24, 12, 17, 22, 24, 24), backgrounds.map { WidgetStyle.RSVP.cardToday(it) })
    }

    @Test
    fun contrast_withoutShadow_meetsWcagOnWhiteAndBlackWallpaper() {
        for (style in listOf(WidgetStyle.SYNTH, WidgetStyle.CLASSIC, WidgetStyle.RSVP)) {
            for (background in SHADOW_BELOW..MAX_BACKGROUND) {
                for (wallpaper in listOf(white, black)) {
                    val behind = (alphaOf(background) shl 24) or (style.backgroundColor and 0xFFFFFF)
                    val base = over(behind, wallpaper)
                    val today = over(white(style.cardToday(background)), base)
                    val later = over(white(style.cardOther), base)
                    fun check(what: String, needed: Double, color: Int, ground: Rgb) {
                        val found = contrast(color, ground)
                        assertTrue("$style at $background%: $what has $found", found >= needed)
                    }

                    // The smallest date is not large text. The halo lightens what is behind the date
                    check("date", 4.5, TEXT, if (style.drawnText) over(style.dateHalo(background), base) else base)
                    check("refresh icon", 3.0, white(100), base)
                    // The colours of `widget_body.xml` and `label_outline.xml`
                    check("label button text", 4.5, 0xD9FFFFFF.toInt(), base)
                    check("label button edge", 3.0, 0x8CFFFFFF.toInt(), base)
                    check("day heading", 4.5, HEADING_TEXT, base)
                    check("title, today", 4.5, TEXT, today)
                    check("time and location, today", 4.5, detailColor(today = true), today)
                    check("title, later day", 4.5, TEXT, later)
                    check("time and location, later day", 4.5, detailColor(today = false), later)
                    check("Now label", 4.5, style.nowText, over(style.nowFill, today))
                }
            }
        }
    }

    @Test
    fun contrast_logoColours_meetWcagOnTheNavyAndTheCards() {
        val colors = colors("values", file = "colors.xml")
        val navy = over(colors.getValue("logo_navy"), black)
        // The cards on the app screen are white at 4%, a step that is to do at 9%
        val cards = listOf(0x0AFFFFFF, 0x17FFFFFF).map { over(it, navy) }
        val needed = mapOf(
            "logo_white" to 4.5, "logo_soft_white" to 4.5, "logo_orange" to 4.5,
            "logo_outline" to 3.0, "logo_todo" to 3.0,
        )
        for ((name, limit) in needed) {
            for (below in listOf(navy) + cards) {
                val found = contrast(colors.getValue(name), below)
                assertTrue("$name has $found on logo_navy or a card", found >= limit)
            }
        }
        // The text of a button on its orange fill
        val button = contrast(colors.getValue("logo_navy"), over(colors.getValue("logo_orange"), navy))
        assertTrue("logo_navy on logo_orange has $button", button >= 4.5)
    }

    /** The colours of one theme, by name, as [file] has them. */
    private fun colors(vararg folders: String, file: String = "widget_colors.xml"): Map<String, Int> {
        val entry = Regex("""<color name="(\w+)">([^<]+)</color>""")
        return folders.fold(emptyMap()) { found, folder ->
            val text = File("src/main/res/$folder/$file").readText()
            found + entry.findAll(text).associate { it.groupValues[1] to argb(it.groupValues[2]) }
        }
    }

    /** Returns [value] as a colour. For a colour of the system's palette: a grey with its lightness. */
    private fun argb(value: String): Int {
        if (value.startsWith("#")) {
            val hex = value.drop(1).toLong(16)
            return (if (value.length == 7) hex or 0xFF000000 else hex).toInt()
        }
        val shade = value.substringAfterLast('_').toInt()
        // The palette's number says how dark: 10 is tone 99, 50 is tone 95, 100 is tone 90, 900 is tone 10
        val tone = when (shade) {
            0 -> 100.0
            10 -> 99.0
            50 -> 95.0
            else -> 100.0 - shade / 10.0
        }
        val light = if (tone > 8) ((tone + 16) / 116).pow(3) else tone / 903.3
        val channel = if (light <= 0.0031308) light * 12.92 else 1.055 * light.pow(1 / 2.4) - 0.055
        val grey = (channel * 255).roundToInt()
        return (0xFF000000.toInt()) or (grey shl 16) or (grey shl 8) or grey
    }

    /** What the drawables put where, by colour name, for one style with plates. */
    private class Plated(
        val style: WidgetStyle,
        val today: List<String>,
        val later: List<String>,
        val datePlate: String,
        val headPlate: String,
        val refreshPlate: List<String>,
        val message: List<String>,
    )

    private val plated = listOf(
        Plated(
            WidgetStyle.SUNSET, listOf("sunset_card", "sunset_card_end"), listOf("sunset_later", "sunset_later_end"),
            "sunset_plate", "sunset_head_plate", listOf("#FFD35C", "#FF8A5C", "#FF5FA8"),
            listOf("sunset_card", "sunset_card_end"),
        ),
        Plated(
            WidgetStyle.TICKET, listOf("ticket_card"), listOf("ticket_later"), "ticket_plate", "ticket_head_plate",
            listOf("ticket_icon_plate"), listOf("ticket_card"),
        ),
        Plated(
            WidgetStyle.BOARD, listOf("board_card"), listOf("board_later"), "board_plate", "board_head_plate",
            listOf("board_icon_plate"), listOf("board_card"),
        ),
        Plated(
            WidgetStyle.MATERIAL, listOf("material_card"), listOf("material_later"), "material_plate",
            "material_head_plate", listOf("material_icon_plate"), listOf("material_card"),
        ),
        Plated(
            WidgetStyle.METRO, listOf("metro_card"), listOf("metro_later"), "metro_plate", "metro_plate",
            listOf("metro_plate"), listOf("metro_card"),
        ),
    )

    @Test
    fun contrast_withPlates_meetsWcagAtEveryBackgroundInBothThemes() {
        val names = R.color::class.java.fields.associate { it.getInt(null) to it.name }
        for (theme in listOf(colors("values"), colors("values", "values-night"))) {
            fun named(name: String) = if (name.startsWith("#")) argb(name) else theme.getValue(name)
            fun of(id: Int) = named(names.getValue(id))
            for (one in plated) {
                val style = one.style
                val colors = requireNotNull(style.plates).colors
                val prefix = style.name.lowercase()
                // The label button is filled like the date's plate. Metro's has no fill: it stands on the bar
                val button = one.datePlate
                for (background in 0..MAX_BACKGROUND) {
                    for (wallpaper in listOf(white, black)) {
                        val behind = (alphaOf(background) shl 24) or (of(colors.bg) and 0xFFFFFF)
                        val base = over(behind, wallpaper)
                        fun check(what: String, needed: Double, color: Int, plates: List<String>) {
                            for (plate in plates) {
                                val found = contrast(color, over(named(plate), base))
                                assertTrue("$style at $background%: $what has $found on $plate", found >= needed)
                            }
                        }

                        // The smallest date is not large text
                        if (style == WidgetStyle.SUNSET) {
                            for (stop in SUNSET_DATE) check("date", 4.5, stop, listOf(one.datePlate))
                        } else {
                            check("date", 4.5, of(colors.date), listOf(one.datePlate))
                        }
                        check("refresh icon", 3.0, of(colors.icon), one.refreshPlate)
                        check("label button text", 4.5, of(colors.buttonText), listOf(button))
                        check("label button edge", 3.0, named("${prefix}_button_edge"), listOf(button))
                        check("day heading", 4.5, of(colors.head), listOf(one.headPlate))
                        check("message", 4.5, of(colors.title), one.message)
                        check("title, today", 4.5, of(colors.title), one.today)
                        check("time and location, today", 4.5, of(colors.detail), one.today)
                        check("title, later day", 4.5, of(colors.titleLater), one.later)
                        check("time and location, later day", 4.5, of(colors.detailLater), one.later)
                        for (today in listOf(true, false)) {
                            val fill = of(if (today) colors.nowFill else colors.nowFillLater)
                            val text = of(if (today) colors.nowText else colors.nowTextLater)
                            val card = over(named((if (today) one.today else one.later).first()), base)
                            val found = contrast(text, over(fill, card))
                            assertTrue("$style at $background%: Now label has $found", found >= 4.5)
                        }
                        // The edge of the bar in the event's colour. Ticket has no bar, and Metro's edge is in the
                        // titles' colours, which are checked above
                        if (style != WidgetStyle.TICKET && style != WidgetStyle.METRO) {
                            for (plate in one.today + one.later) {
                                val found = contrast(named("${prefix}_outline"), over(named(plate), base))
                                assertTrue("$style at $background%: bar edge has $found on $plate", found >= 3.0)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun onColor_onAnyEventColour_hasAtLeast4_5() {
        val steps = (0..255 step 15).toList()
        for (r in steps) {
            for (g in steps) {
                for (b in steps) {
                    val color = 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
                    val found = contrast(onColor(color), over(color, black))
                    assertTrue("#${color.toUInt().toString(16)}: $found", found >= 4.5)
                }
            }
        }
    }
}
