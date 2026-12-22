package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** WCAG 2.2 contrast of the styles, calculated from the same table the widget draws from. */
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
    fun cardToday_classicFrom65To78Percent_isLessWhite() {
        val cards = listOf(0, 64, 65, 70, 78, 79, 95).map { WidgetStyle.CLASSIC.cardToday(it) }

        assertEquals(listOf(28, 28, 14, 19, 27, 28, 28), cards)
    }

    @Test
    fun contrast_withoutShadow_meetsWcagOnWhiteAndBlackWallpaper() {
        for (style in WidgetStyle.entries) {
            for (background in SHADOW_BELOW..MAX_BACKGROUND) {
                for (wallpaper in listOf(white, black)) {
                    val behind = (alphaOf(background) shl 24) or (BACKGROUND_COLOR and 0xFFFFFF)
                    val base = over(behind, wallpaper)
                    val today = over(white(style.cardToday(background)), base)
                    val later = over(white(style.cardOther), base)
                    fun check(what: String, needed: Double, color: Int, ground: Rgb) {
                        val found = contrast(color, ground)
                        assertTrue("$style at $background%: $what has $found", found >= needed)
                    }

                    // Large text needs 3:1. The halo lightens what is behind the date
                    check("date", 3.0, TEXT, if (style.drawnText) over(DATE_HALO, base) else base)
                    check("refresh icon", 3.0, white(100), base)
                    // The colours of `widget_body.xml` and `label_outline.xml`
                    check("label button text", 4.5, 0xD9FFFFFF.toInt(), base)
                    check("label button edge", 3.0, 0x8CFFFFFF.toInt(), base)
                    check("day heading", 4.5, HEADING_TEXT, base)
                    check("title, today", 4.5, TEXT, today)
                    check("time and location, today", 4.5, detailColor(today = true), today)
                    check("title, later day", 4.5, TEXT, later)
                    check("time and location, later day", 4.5, detailColor(today = false), later)
                    check("Now label", 4.5, NOW_TEXT, over(style.nowFill, today))
                }
            }
        }
    }
}
