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
    fun space_at100Percent_isTheStylesOwn() {
        assertEquals(5f, gapDp(5f, 100))
        assertEquals(8f, paddingDp(8f, 100))
        assertEquals(56f, cardHeightDp(56, 100, gaps = 10f))
        assertEquals(38f, cardHeightDp(38, 100, gaps = 10f))
    }

    @Test
    fun cardHeightDp_atEverySpace_leavesA44DpTarget() {
        for (space in SPACE.min..SPACE.max step SPACE.step) {
            // A full row's card takes the tap itself
            assertTrue(cardHeightDp(56, space, 2 * gapDp(5f, space)) >= 44f)
            // A one-line row takes it with its gaps: the smallest are Material's and Metro's
            for ((height, gap) in listOf(38 to 5f, 45 to 1.5f, 44 to 2f)) {
                val gaps = 2 * gapDp(gap, space)
                assertTrue("$height at $space%", cardHeightDp(height, space, gaps) + gaps >= 44f)
            }
        }
    }

    @Test
    fun gapDp_atTheLeastSpace_keepsAStylesGapAPixel() {
        // A Material card has 1.5 dp above and below it within a day
        assertEquals(1f, gapDp(1.5f, SPACE.min))
        assertEquals(1f, gapDp(5f, SPACE.min))
        assertEquals(0f, gapDp(0f, SPACE.min))
    }

    @Test
    fun daySpaceDp_at100Percent_is16Dp() {
        assertEquals(16f, daySpaceDp(100))
        assertEquals(6.4f, daySpaceDp(DAY_SPACE.start), 0.001f)
    }

    @Test
    fun daySpaceDp_atEverySpace_keepsMoreThanTheRoomUnderAHeading() {
        // The room under a heading is 3 dp, so a day stays easy to tell from the one before it
        for (percent in DAY_SPACE.min..DAY_SPACE.max step DAY_SPACE.step) {
            assertTrue("$percent%", daySpaceDp(percent) > 3f)
        }
    }

    @Test
    fun textScale_isThePhonesTimesTheSliders() {
        assertTrue(twoLines(364, Look(WidgetStyle.SYNTH, 0, eventText = 130).textScale(1f)))
        assertFalse(twoLines(364, Look(WidgetStyle.SYNTH, 0, eventText = 80).textScale(1.3f)))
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
        assertEquals(1, locationLines(1.29f, narrow = false))
        assertEquals(2, locationLines(1.3f, narrow = false))
    }

    @Test
    fun locationLines_narrowRow_isTwo() {
        assertEquals(2, locationLines(1f, narrow = true))
    }

    @Test
    fun header_under200DpWide_isGone() {
        assertFalse(widgetSize(199, 558, 1f).header)
        assertTrue(widgetSize(200, 558, 1f).header)
    }

    @Test
    fun header_lowWidget_isGone() {
        assertFalse(widgetSize(364, 102, 1f).header)
    }

    @Test
    fun widgetSize_narrowButTall_isNotLow() {
        // Its rows keep their location
        assertFalse(widgetSize(177, 558, 1f).low)
    }

    @Test
    fun narrow_under220Dp_isTrue() {
        assertTrue(widgetSize(219, 558, 1f).narrow)
        assertFalse(widgetSize(220, 558, 1f).narrow)
    }

    @Test
    fun twoLists_from600Dp_isTrue() {
        assertFalse(widgetSize(599, 558, 1f).twoLists)
        assertTrue(widgetSize(600, 558, 1f).twoLists)
    }

    @Test
    fun needDrawingEach_sizesThatDrawTheSame_isFalse() {
        assertFalse(needDrawingEach(emptyList(), todayWidget = false, textScale = 1f, TimeSetting()))
        val sizes = listOf(widgetSize(364, 558, 1f), widgetSize(560, 300, 1f))
        assertFalse(needDrawingEach(sizes, todayWidget = false, textScale = 1f, TimeSetting()))
    }

    /** Returns whether the first widget, or with [todayWidget] the today widget, needs both sizes drawn. */
    private fun differ(
        one: WidgetSize,
        other: WidgetSize,
        todayWidget: Boolean = false,
        time: TimeSetting = TimeSetting(),
    ): Boolean = needDrawingEach(listOf(one, other), todayWidget, textScale = 1f, time)

    @Test
    fun needDrawingEach_uprightAndTurnedThatDiffer_isTrue() {
        // Two lists, a low widget, narrow rows, and the header for its width
        assertTrue(differ(widgetSize(560, 558, 1f), widgetSize(900, 558, 1f)))
        assertTrue(differ(widgetSize(364, 558, 1f), widgetSize(364, 102, 1f)))
        assertTrue(differ(widgetSize(210, 558, 1f), widgetSize(364, 558, 1f)))
        assertTrue(differ(widgetSize(190, 558, 1f), widgetSize(210, 558, 1f)))
    }

    @Test
    fun needDrawingEach_todayWidget_looksAtNarrowRowsAndTheLength() {
        assertFalse(differ(widgetSize(560, 558, 1f), widgetSize(900, 102, 1f), todayWidget = true))
        assertTrue(differ(widgetSize(210, 558, 1f), widgetSize(364, 558, 1f), todayWidget = true))
    }

    @Test
    fun needDrawingEach_sizesAroundTheLengthLimit_differWithTheTimeOnTheRight() {
        val time = TimeSetting(right = true, length = true)
        val sizes = listOf(widgetSize(250, 558, 1f), widgetSize(364, 558, 1f))
        // At 250 dp the time stands above the title, at 364 dp at the right: two drawings
        assertTrue(needDrawingEach(sizes, todayWidget = false, textScale = 1f, time))
        // With the time on the left, or without the length, one drawing serves both
        assertFalse(needDrawingEach(sizes, todayWidget = false, textScale = 1f, TimeSetting(right = true)))
        assertFalse(needDrawingEach(sizes, todayWidget = false, textScale = 1f, TimeSetting()))
        // The today widget likewise: at 250 dp only the start shows, at 364 dp the length too
        assertTrue(needDrawingEach(sizes, todayWidget = true, textScale = 1f, time))
        assertFalse(needDrawingEach(sizes, todayWidget = true, textScale = 1f, TimeSetting(right = true)))
    }

    @Test
    fun widgetSize_noSizeTold_isNotLowAnd250Dp() {
        assertEquals(WidgetSize(widthDp = 250, low = false), widgetSize(0, 0, 1f))
    }

    @Test
    fun dateRoom_wideLabelInANarrowWidget_isTooSmallForADate() {
        // 200 dp with a label button of 130, which is what a long label takes at 200% text
        assertTrue(dateRoom(200, 130) < MIN_DATE_ROOM_DP)
        assertTrue(dateRoom(200, 48) >= MIN_DATE_ROOM_DP)
        assertEquals(171, dateRoom(200, 0))
    }

    @Test
    fun dateRoom_withoutTheRefreshButton_theDateGetsItsRoom() {
        // 29 dp beside the date instead of 77: the date gains the refresh button's 48 dp
        assertEquals(200 - 29, dateRoom(200, 0))
        assertEquals(200 - 29 - 48, dateRoom(200, 48))
    }

    @Test
    fun timeBeside_from220DpAndUnder130PercentText_isTrueOnlyThere() {
        val cases = listOf(219 to 1f, 220 to 1f, 220 to 1.29f, 220 to 1.3f)

        assertEquals(listOf(false, true, true, false), cases.map { (width, scale) -> timeBeside(width, scale) })
    }

    @Test
    fun timeOnRight_withoutRoom_isFalse() {
        assertFalse(timeOnRight(219, 1f, length = false))
        assertFalse(timeOnRight(364, 1.3f, length = false))
        assertFalse(timeOnRight(279, 1f, length = true))
    }

    @Test
    fun timeOnRight_withRoom_isTrue() {
        assertTrue(timeOnRight(220, 1f, length = false))
        assertTrue(timeOnRight(279, 1f, length = false))
        assertTrue(timeOnRight(280, 1f, length = true))
        assertTrue(timeOnRight(364, 1.29f, length = true))
    }

    @Test
    fun showsLength_inAOneLineRow_onlyWhereTheTimeHasRoom() {
        val time = TimeSetting(right = true, length = true)
        // A full row always shows it
        assertTrue(showsLength(oneLine = false, widthDp = 220, textScale = 1f, time))
        // A one-line row under 280 dp keeps only the start, so that the time stays on one line
        assertFalse(showsLength(oneLine = true, widthDp = 279, textScale = 1f, time))
        assertTrue(showsLength(oneLine = true, widthDp = 280, textScale = 1f, time))
        // Without the length on, or the time on the left, there is nothing to show
        assertFalse(showsLength(oneLine = true, widthDp = 364, textScale = 1f, TimeSetting(right = true)))
        assertFalse(showsLength(oneLine = false, widthDp = 364, textScale = 1f, TimeSetting(length = true)))
    }

    @Test
    fun rightCardHeightDp_atEverySpace_makesARowOf44Dp() {
        for (space in SPACE.min..SPACE.max step SPACE.step) {
            val gaps = 2 * gapDp(5f, space)
            assertEquals("space $space", 44.0, (rightCardHeightDp(gaps) + gaps).toDouble(), 0.01)
        }
        // At the start value of 60% the card itself is 38 dp
        assertEquals(38.0, rightCardHeightDp(2 * gapDp(5f, 60)).toDouble(), 0.01)
    }

    @Test
    fun dateRoom_withMoreBesideTheDate_isThatMuchLess() {
        assertEquals(listOf(171, 91, 41), listOf(dateRoom(200, 0), dateRoom(200, 0, 109), dateRoom(200, 50, 109)))
    }

    /** The made-up sizes of a fold: folded upright and turned, unfolded upright and turned. */
    private val foldSizes = listOf(
        widgetSize(350, 558, 1f),
        widgetSize(750, 558, 1f),
        widgetSize(640, 558, 1f),
        widgetSize(850, 558, 1f),
    )

    /** The picked sizes of [sizes] on a screen [screenWidthDp] wide: each index with the width it is drawn at. */
    private fun picked(sizes: List<WidgetSize>, screenWidthDp: Int): List<Pair<Int, Int>> =
        pickSizes(sizes, screenWidthDp, todayWidget = false, textScale = 1f, TimeSetting())
            .map { it.key to it.value.widthDp }

    @Test
    fun pickSizes_unfolded_putsTheCurrentScreenSecond() {
        // On the unfolded screen (880 dp) all four sizes fit; the narrowest stays for when the phone folds
        assertEquals(listOf(0 to 350, 3 to 640, 2 to 640, 1 to 640), picked(foldSizes, screenWidthDp = 880))
    }

    @Test
    fun pickSizes_folded_keepsTheNarrowestAndThenTheWideOnes() {
        // On the folded screen (400 dp) only 350 dp fits
        assertEquals(listOf(0 to 350, 2 to 640, 1 to 640, 3 to 640), picked(foldSizes, screenWidthDp = 400))
    }

    @Test
    fun pickSizes_turnedSizesOfOtherHeights_eachKeepsItsOwnSize() {
        // Sent only for the lowest of the wide ones, 640 x 700 dp would get the 350 dp layout: it is nearer
        val sizes = listOf(widgetSize(350, 700, 1f), widgetSize(750, 330, 1f), widgetSize(640, 700, 1f), widgetSize(850, 500, 1f))
        assertEquals(listOf(0 to 350, 2 to 640, 1 to 640, 3 to 640), picked(sizes, screenWidthDp = 700))
    }

    @Test
    fun pickSizes_twoSizesOfEachLayout_putsOneOfEachFirst() {
        val sizes = listOf(350, 360, 640, 750).map { widgetSize(it, 558, 1f) }
        assertEquals(listOf(0 to 350, 3 to 640, 1 to 350, 2 to 640), picked(sizes, screenWidthDp = 880))
    }

    @Test
    fun pickSizes_moreSizesThanAndroidTakes_keepsSixteen() {
        val sizes = (0 until 20).map { widgetSize(300 + it, 558, 1f) }
        assertEquals(16, picked(sizes, screenWidthDp = 880).size)
    }

    @Test
    fun pickSizes_noSizes_isEmpty() {
        assertEquals(emptyList<Pair<Int, Int>>(), picked(emptyList(), screenWidthDp = 400))
    }

    @Test
    fun keepSize_firstSize_staysEvenOverTheLimit() {
        assertTrue(keepSize(keptCount = 0, bytesAfter = MAX_UPDATE_BYTES + 1))
    }

    @Test
    fun keepSize_secondWorstCaseSize_isDropped() {
        // The largest size measured was 333,104 bytes (the longest texts); two of them pass the limit
        assertFalse(keepSize(keptCount = 1, bytesAfter = 666_208))
    }

    @Test
    fun keepSize_smallerSize_staysWhileTheUpdateFits() {
        assertTrue(keepSize(keptCount = 3, bytesAfter = 400_000))
    }

    @Test
    fun keepSize_atTheLimit_stays() {
        assertTrue(keepSize(keptCount = 1, bytesAfter = MAX_UPDATE_BYTES))
    }

    @Test
    fun keepSize_afterADrop_theNextSizeIsTriedAgainstTheKeptOnes() {
        // A wide size that passes the limit is dropped; a narrower one after it still fits the kept set
        assertFalse(keepSize(keptCount = 1, bytesAfter = MAX_UPDATE_BYTES + 1))
        assertTrue(keepSize(keptCount = 1, bytesAfter = 300_000))
    }

    @Test
    fun keptSizes_afterADrop_theNextSizeIsKeptWhenItFits() {
        // With the first size kept, the second passes the limit; the third fits with the first alone
        val bytes = mapOf(
            listOf(0) to 100_000,
            listOf(0, 1) to MAX_UPDATE_BYTES + 1,
            listOf(0, 2) to 300_000,
        )
        assertEquals(listOf(0, 2), keptSizes(3) { bytes.getValue(it) })
    }

    @Test
    fun keptSizes_firstSize_staysEvenOverTheLimit() {
        assertEquals(listOf(0), keptSizes(2) { MAX_UPDATE_BYTES + 1 })
    }

    @Test
    fun imageBudget_afterTheFirstThatDoesNotFit_takesNoMore() {
        // Two thirds of Android's 6 x width x height
        val budget = ImageBudget(imageCap(1000, 2000))

        assertTrue(budget.take(8_000_000))
        assertFalse(budget.take(8_000_001))
        assertFalse(budget.take(1))
        assertTrue(budget.full)
    }

    @Test
    fun widgetNumbers_countByWidgetId_fromOne() {
        assertEquals(mapOf(7 to 1, 40 to 2), widgetNumbers(listOf(40, 7)))
        assertEquals(mapOf(12 to 1), widgetNumbers(listOf(12)))
    }
}
