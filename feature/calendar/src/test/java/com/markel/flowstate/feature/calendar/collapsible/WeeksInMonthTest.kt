package com.markel.flowstate.feature.calendar.calendarview.collapsible

import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.weeksInMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

/**
 * Row-count regression tests for `weeksInMonth`, which must match the rows
 * the kizitonwose grid actually renders with `OutDateStyle.EndOfGrid`:
 * rows START on [firstDayOfWeek] and END on the day BEFORE the next one.
 */
class WeeksInMonthTest {

    @Test
    fun `february 2021 spans exactly 4 weeks starting monday`() {
        // Feb 1 2021 was a Monday and Feb 28 a Sunday: rows Feb 1 … Feb 28.
        assertEquals(4, weeksInMonth(YearMonth.of(2021, 2), DayOfWeek.MONDAY))
    }

    @Test
    fun `february 2021 spans 5 weeks starting sunday`() {
        // Rows Jan 31 … Mar 6 (the last row is padded to Saturday).
        assertEquals(5, weeksInMonth(YearMonth.of(2021, 2), DayOfWeek.SUNDAY))
    }

    @Test
    fun `may 2022 spans 6 weeks starting monday`() {
        // Regression: May 1 2022 was a Sunday and May 31 a Tuesday, so the
        // last grid row runs to Sunday Jun 5 — 6 rows. An earlier version
        // aligned the row end to the NEXT Monday and counted 7.
        assertEquals(6, weeksInMonth(YearMonth.of(2022, 5), DayOfWeek.MONDAY))
    }

    @Test
    fun `august 2026 spans 6 weeks starting sunday`() {
        // Regression: Aug 1 2026 is a Saturday — rows Jul 26 … Sep 5, 6 rows.
        assertEquals(6, weeksInMonth(YearMonth.of(2026, 8), DayOfWeek.SUNDAY))
    }

    @Test
    fun `january 2022 spans 6 weeks starting monday`() {
        // Jan 1 2022 was a Saturday — rows Dec 27 … Feb 6.
        assertEquals(6, weeksInMonth(YearMonth.of(2022, 1), DayOfWeek.MONDAY))
    }

    @Test
    fun `july 2022 spans 6 weeks starting sunday`() {
        // Jul 1 2022 was a Friday — rows Jun 26 … Aug 6.
        assertEquals(6, weeksInMonth(YearMonth.of(2022, 7), DayOfWeek.SUNDAY))
    }

    @Test
    fun `december 2024 spans 6 weeks starting monday`() {
        // Dec 1 2024 was a Sunday — rows Nov 25 … Jan 5 2025.
        assertEquals(6, weeksInMonth(YearMonth.of(2024, 12), DayOfWeek.MONDAY))
    }
}
