package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizeTest {

    @Test
    fun `at normal text a widget is low under 200 dp`() {
        assertTrue(widgetSize(364, 199, 1f).low)
        assertFalse(widgetSize(364, 200, 1f).low)
    }

    @Test
    fun `at 200 percent text a widget is low under 245 dp`() {
        assertTrue(widgetSize(364, 244, 2f).low)
        assertFalse(widgetSize(364, 245, 2f).low)
    }

    @Test
    fun `the today widget gets two lines under 220 dp`() {
        assertTrue(twoLines(219, 1f))
        assertFalse(twoLines(220, 1f))
    }

    @Test
    fun `the today widget gets two lines from 130 percent text`() {
        assertFalse(twoLines(364, 1.29f))
        assertTrue(twoLines(364, 1.3f))
    }

    @Test
    fun `a location gets a second line from 130 percent text`() {
        assertEquals(1, locationLines(1.29f))
        assertEquals(2, locationLines(1.3f))
    }

    @Test
    fun `a home screen that tells no size gets the header and 250 dp`() {
        assertEquals(WidgetSize(widthDp = 250, low = false), widgetSize(0, 0, 1f))
    }
}
