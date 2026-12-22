package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** WCAG 2.2 contrast of the styles, calculated from the same table the widget draws from. */
class WidgetStyleTest {

    private class Rgb(val r: Double, val g: Double, val b: Double)

    private val white = Rgb(1.0, 1.0, 1.0)
    private val black = Rgb(0.0, 0.0, 0.0)

    /** Returns [colour] with its alpha, drawn over [below]. */
    private fun over(colour: Int, below: Rgb): Rgb {
        val alpha = (colour ushr 24) / 255.0
        fun mix(shift: Int, under: Double) = alpha * ((colour shr shift) and 0xFF) / 255.0 + (1 - alpha) * under
        return Rgb(mix(16, below.r), mix(8, below.g), mix(0, below.b))
    }

    private fun luminance(colour: Rgb): Double {
        fun linear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * linear(colour.r) + 0.7152 * linear(colour.g) + 0.0722 * linear(colour.b)
    }

    /** Returns the contrast of a text of [colour] on [ground]. */
    private fun contrast(colour: Int, ground: Rgb): Double {
        val (high, low) = listOf(luminance(over(colour, ground)), luminance(ground)).sortedDescending()
        return (high + 0.05) / (low + 0.05)
    }

    @Test
    fun shadow_isBelow65PercentBackground() {
        assertTrue(hasShadow(0))
        assertTrue(hasShadow(64))
        assertEquals(false, hasShadow(65))
        assertEquals(false, hasShadow(MAX_BACKGROUND))
    }

    @Test
    fun classicTodayCard_takesLessFrom65To78PercentBackground() {
        val cards = listOf(0, 64, 65, 70, 78, 79, 95).map { WidgetStyle.CLASSIC.cardToday(it) }

        assertEquals(listOf(28, 28, 14, 19, 27, 28, 28), cards)
    }

    @Test
    fun contrast_withoutShadow_meetsWcagOnWhiteAndBlackWallpaper() {
        for (style in WidgetStyle.entries) {
            for (background in SHADOW_BELOW..MAX_BACKGROUND) {
                for (wallpaper in listOf(white, black)) {
                    val behind = (alphaOf(background) shl 24) or (BACKGROUND_COLOUR and 0xFFFFFF)
                    val base = over(behind, wallpaper)
                    val today = over(white(style.cardToday(background)), base)
                    val later = over(white(style.cardOther), base)
                    fun check(what: String, needed: Double, colour: Int, ground: Rgb) {
                        val found = contrast(colour, ground)
                        assertTrue("$style at $background%: $what has $found", found >= needed)
                    }

                    // Large text needs 3:1. The halo lightens what is behind the date
                    check("date", 3.0, TEXT, if (style.drawnText) over(DATE_HALO, base) else base)
                    check("day heading", 4.5, HEADING_TEXT, base)
                    check("title, today", 4.5, TEXT, today)
                    check("time, today", 4.5, TEXT, today)
                    check("title, later day", 4.5, TEXT, later)
                    check("time, later day", 4.5, TEXT_SOFT, later)
                    check("Now label", 4.5, style.nowText, over(style.nowFill, today))
                }
            }
        }
    }
}
