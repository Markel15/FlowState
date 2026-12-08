package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import java.time.DayOfWeek
import java.time.YearMonth

/**
 * Pure pixel geometry of the fold: the window height and the vertical shift
 * of the month grid as a function of the fold progress (0 = month, 1 = week).
 *
 * The geometry is derived from fixed-height day rows, so it is exact and
 * stable during a gesture — the window moves, the grid never re-measures.
 */
internal class FoldGeometry(
    val rowPx: Float,
    val rows: Int,
    val anchorRow: Int,
) {
    val minHeight: Float = rowPx
    val maxHeight: Float = rowPx * rows
    val span: Float = maxHeight - minHeight

    fun heightAt(progress: Float): Float =
        maxHeight - span * progress.coerceIn(0f, 1f)

    fun progressAt(height: Float): Float {
        val h = height.coerceIn(minHeight, maxHeight)
        return if (span <= 0f) 1f else (maxHeight - h) / span
    }

    /** Distance the grid slides down to pin the anchor row at the top. */
    fun shiftAt(progress: Float): Float = anchorRow * rowPx * progress.coerceIn(0f, 1f)

    /** Converts a release velocity (px/s, positive = down) into progress/s. */
    fun progressVelocity(velocityPx: Float): Float =
        if (span <= 0f) 0f else -velocityPx / span
}

/**
 * Number of week rows the month grid renders for [month], aligned to
 * [firstDayOfWeek] — matches the library's `OutDateStyle.EndOfGrid` layout.
 *
 * IMPORTANT: this is the number of rows that are actually PAINTED, not the
 * number of "natural" weeks the month spans. With `EndOfGrid` the library
 * pads every page to a fixed 6 x 7 grid (see its `MonthData`/
 * `getCalendarMonthData`: it appends `(6 - weeksInMonth) * 7` out-days), so a
 * month that spans only 4 or 5 natural weeks still renders 6 rows — the last
 * one(s) filled with days of the following month.
 */
@Suppress("UNUSED_PARAMETER")
fun weeksInMonth(month: YearMonth, firstDayOfWeek: DayOfWeek): Int = END_OF_GRID_ROWS

/** Rows every month page renders with `OutDateStyle.EndOfGrid`. */
private const val END_OF_GRID_ROWS = 6
