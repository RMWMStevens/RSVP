package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizeTest {

    @Test
    fun widgetSize_normalText_isLowUnder200Dp() {
        assertTrue(widgetSize(364, 199, 1f).low)
        assertFalse(widgetSize(364, 200, 1f).low)
    }

    @Test
    fun widgetSize_200PercentText_isLowUnder245Dp() {
        assertTrue(widgetSize(364, 244, 2f).low)
        assertFalse(widgetSize(364, 245, 2f).low)
    }

    @Test
    fun twoLines_under220Dp_isTrue() {
        assertTrue(twoLines(219, 1f))
        assertFalse(twoLines(220, 1f))
    }

    @Test
    fun twoLines_from130PercentText_isTrue() {
        assertFalse(twoLines(364, 1.29f))
        assertTrue(twoLines(364, 1.3f))
    }

    @Test
    fun locationLines_from130PercentText_isTwo() {
        assertEquals(1, locationLines(1.29f))
        assertEquals(2, locationLines(1.3f))
    }

    @Test
    fun widgetSize_noSizeTold_hasHeaderAnd250Dp() {
        assertEquals(WidgetSize(widthDp = 250, low = false), widgetSize(0, 0, 1f))
    }
}
