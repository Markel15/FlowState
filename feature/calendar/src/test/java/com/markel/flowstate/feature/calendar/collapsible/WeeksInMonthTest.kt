package com.markel.flowstate.feature.calendar.collapsible

import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.weeksInMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

/**
 * Row-count regression tests for `weeksInMonth`, which must match the rows
 * the kizitonwose grid actually PAINTS with `OutDateStyle.EndOfGrid`.
 *
 * EndOfGrid pads every month page to a fixed 6 x 7 grid (see the library's
 * `MonthData`: it appends `(6 - weeksInMonth) * 7` out-days). So even a month
 * that only spans 4 or 5 "natural" weeks renders 6 rows, the last one(s)
 * filled with days of the next month. The fold geometry must count those
 * padding rows too: they are painted, they slide, and the window opens over
 * them — ignoring them made the fold snap a row off on such months.
 */
class WeeksInMonthTest {

    @Test
    fun `february 2021 spans exactly 4 natural weeks but the grid still pads to 6 rows`() {
        // Feb 1 2021 was a Monday and Feb 28 a Sunday: 4 natural weeks, but
        // EndOfGrid pads to 6 rows (filled with March days).
        assertEquals(6, weeksInMonth(YearMonth.of(2021, 2), DayOfWeek.MONDAY))
    }

    @Test
    fun `february 2021 starting sunday also renders 6 rows`() {
        // 5 natural rows (Jan 31 … Mar 6), padded to 6.
        assertEquals(6, weeksInMonth(YearMonth.of(2021, 2), DayOfWeek.SUNDAY))
    }

    @Test
    fun `may 2022 renders 6 rows`() {
        // May 1 2022 was a Sunday and May 31 a Tuesday → 6 natural rows.
        assertEquals(6, weeksInMonth(YearMonth.of(2022, 5), DayOfWeek.MONDAY))
    }

    @Test
    fun `august 2026 renders 6 rows`() {
        // Aug 1 2026 is a Saturday → rows Jul 26 … Sep 5: 6 natural rows.
        assertEquals(6, weeksInMonth(YearMonth.of(2026, 8), DayOfWeek.SUNDAY))
    }

    @Test
    fun `january 2022 renders 6 rows`() {
        assertEquals(6, weeksInMonth(YearMonth.of(2022, 1), DayOfWeek.MONDAY))
    }

    @Test
    fun `december 2024 renders 6 rows`() {
        assertEquals(6, weeksInMonth(YearMonth.of(2024, 12), DayOfWeek.MONDAY))
    }

    @Test
    fun `every month of every starting day renders exactly 6 rows`() {
        // The invariant the fold geometry depends on: whatever the month and
        // whatever the locale's first day of week, the painted grid is 6 rows.
        val end = YearMonth.of(2027, 12)
        var month = YearMonth.of(2024, 1)
        while (!month.isAfter(end)) {
            for (firstDay in DayOfWeek.entries) {
                assertEquals(
                    "month=$month firstDayOfWeek=$firstDay",
                    6,
                    weeksInMonth(month, firstDay),
                )
            }
            month = month.plusMonths(1)
        }
    }
}
