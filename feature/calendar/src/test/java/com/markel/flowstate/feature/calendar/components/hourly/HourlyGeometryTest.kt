package com.markel.flowstate.feature.calendar.components.hourly

import org.junit.Assert.assertEquals
import org.junit.Test

class HourlyGeometryTest {

    // --- column widths ----------------------------------------------------

    @Test
    fun `a single day takes the whole width`() {
        assertEquals(1f, columnFraction(0, 0, dayCount = 1, progress = 0f), 0f)
        assertEquals(1f, columnFraction(0, 0, dayCount = 1, progress = 1f), 0f)
    }

    @Test
    fun `a week splits the width evenly`() {
        val fractions = (0..6).map { columnFraction(it, 0, dayCount = 7, progress = 1f) }
        fractions.forEach { assertEquals(1f / 7f, it, 1e-6f) }
    }

    @Test
    fun `the day layout hides every column but the selected one`() {
        val fractions = (0..6).map { columnFraction(it, selectedIndex = 3, dayCount = 7, progress = 0f) }
        assertEquals(1f, fractions[3], 0f)
        assertEquals(0f, fractions.filterIndexed { index, _ -> index != 3 }.sum(), 0f)
    }

    @Test
    fun `half way the selected day keeps the day column`() {
        // lerp(1, 1/7, 0.5) and lerp(0, 1/7, 0.5): the sum is still 1, so the
        // row stays full while the morph runs.
        assertEquals((1f + 1f / 7f) / 2f, columnFraction(3, 3, dayCount = 7, progress = 0.5f), 1e-6f)
        assertEquals(1f / 14f, columnFraction(0, 3, dayCount = 7, progress = 0.5f), 1e-6f)
    }

    @Test
    fun `progress outside zero and one is clamped`() {
        assertEquals(1f / 7f, columnFraction(0, 0, dayCount = 7, progress = 5f), 1e-6f)
        assertEquals(1f, columnFraction(0, 0, dayCount = 1, progress = -3f), 1e-6f)
    }

    // --- card insets ------------------------------------------------------

    @Test
    fun `week cards keep half the column gap on each side`() {
        val insets = hourCellInsets(progress = 1f)
        assertEquals(1.5f, insets.startDp, 1e-6f)
        assertEquals(1.5f, insets.endDp, 1e-6f)
        assertEquals(2f, insets.verticalDp, 0f)
        assertEquals(97f, insets.cardWidthDp(100f), 1e-4f)
    }

    @Test
    fun `day cards are inset four dp on both sides`() {
        val insets = hourCellInsets(progress = 0f)
        assertEquals(4f, insets.startDp, 1e-6f)
        assertEquals(4f, insets.endDp, 1e-6f)
        assertEquals(2f, insets.verticalDp, 0f)
        assertEquals(92f, insets.cardWidthDp(100f), 1e-4f)
    }

    @Test
    fun `the vertical inset never changes, so the hour rhythm holds`() {
        listOf(0f, 0.25f, 0.5f, 1f).forEach { progress ->
            assertEquals(HourCellVerticalInsetDp, hourCellInsets(progress).verticalDp, 0f)
        }
    }

    // --- corners ----------------------------------------------------------

    @Test
    fun `the day layout is rounded on the left and square on the right`() {
        val middle = hourCellCorners(dayIndex = 0, dayCount = 1, hour = 12, progress = 0f)
        assertEquals(8f, middle.topStartDp, 1e-6f)
        assertEquals(8f, middle.bottomStartDp, 1e-6f)
        assertEquals(0f, middle.topEndDp, 1e-6f)
        assertEquals(0f, middle.bottomEndDp, 1e-6f)

        val first = hourCellCorners(dayIndex = 0, dayCount = 1, hour = 0, progress = 0f)
        assertEquals(12f, first.topStartDp, 1e-6f)
        assertEquals(8f, first.bottomStartDp, 1e-6f)
    }

    @Test
    fun `week cards are independent and the block has big outer corners`() {
        val middle = hourCellCorners(dayIndex = 3, dayCount = 7, hour = 12, progress = 1f)
        assertEquals(8f, middle.topStartDp, 1e-6f)
        assertEquals(8f, middle.topEndDp, 1e-6f)
        assertEquals(8f, middle.bottomStartDp, 1e-6f)
        assertEquals(8f, middle.bottomEndDp, 1e-6f)

        val firstDayTop = hourCellCorners(dayIndex = 0, dayCount = 7, hour = 0, progress = 1f)
        assertEquals(12f, firstDayTop.topStartDp, 1e-6f)
        assertEquals(8f, firstDayTop.topEndDp, 1e-6f)

        val lastDayBottom = hourCellCorners(dayIndex = 6, dayCount = 7, hour = 23, progress = 1f)
        assertEquals(8f, lastDayBottom.bottomStartDp, 1e-6f)
        assertEquals(12f, lastDayBottom.bottomEndDp, 1e-6f)
    }

    @Test
    fun `a one day week gets the outer radius on both sides`() {
        val top = hourCellCorners(dayIndex = 0, dayCount = 1, hour = 0, progress = 1f)
        assertEquals(12f, top.topStartDp, 1e-6f)
        assertEquals(12f, top.topEndDp, 1e-6f)
    }

    @Test
    fun `half way the corners sit between the two layouts`() {
        val corners = hourCellCorners(dayIndex = 0, dayCount = 7, hour = 0, progress = 0.5f)
        // day 12/0 -> week 12/8, so the right corner is already half open.
        assertEquals(12f, corners.topStartDp, 1e-6f)
        assertEquals(4f, corners.topEndDp, 1e-6f)
    }

    // --- chips ------------------------------------------------------------

    @Test
    fun `the day chip stops short of its card`() {
        val slot = chipSlotInsets(progress = 0f)
        assertEquals(4f, slot.startDp, 1e-6f)
        assertEquals(19f, slot.endDp, 1e-6f)
        // On a 360 dp screen the day column is 304 dp: the chip is 281 dp, the
        // width the old day slot produced.
        assertEquals(281f, slot.slotWidthDp(304f), 1e-4f)
    }

    @Test
    fun `the week chip fills the card`() {
        val slot = chipSlotInsets(progress = 1f)
        val card = hourCellInsets(progress = 1f)
        assertEquals(card.startDp, slot.startDp, 1e-6f)
        assertEquals(card.endDp, slot.endDp, 1e-6f)
    }

    @Test
    fun `the chip slot closes gradually towards the week`() {
        // 19 dp -> 1.5 dp: half way is 10.25 dp, so the morph never snaps.
        assertEquals(10.25f, chipSlotInsets(0.5f).endDp, 1e-6f)
    }

    @Test
    fun `overlapping chips pack tighter in the week`() {
        assertEquals(3f, chipGapDp(progress = 0f), 1e-6f)
        assertEquals(1f, chipGapDp(progress = 1f), 1e-6f)
        assertEquals(2f, chipGapDp(progress = 0.5f), 1e-6f)
    }
}
