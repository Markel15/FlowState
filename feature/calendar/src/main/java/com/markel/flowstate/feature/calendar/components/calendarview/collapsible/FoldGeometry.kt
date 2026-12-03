package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import com.kizitonwose.calendar.core.atStartOfMonth
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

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
 * [firstDayOfWeek] — matches the library's `OutDateStyle.EndOfGrid` layout:
 * every page's rows START on [firstDayOfWeek] and END on the day before the
 * next [firstDayOfWeek] (e.g. Sunday-first grids end on Saturday).
 */
fun weeksInMonth(month: YearMonth, firstDayOfWeek: DayOfWeek): Int {
    val first = month.atStartOfMonth().with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    val last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(firstDayOfWeek.minus(1)))
    val inclusiveDays = ChronoUnit.DAYS.between(first, last) + 1
    return ((inclusiveDays + 6) / 7).toInt()
}
