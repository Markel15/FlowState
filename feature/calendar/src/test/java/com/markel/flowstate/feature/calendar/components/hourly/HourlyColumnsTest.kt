package com.markel.flowstate.feature.calendar.components.hourly

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HourlyColumnsTest {

    private val wednesday = LocalDate.of(2026, 3, 18)
    private val week = weekDates(wednesday, DayOfWeek.MONDAY)

    @Test
    fun `resting on the day layout only the selected day is drawn`() {
        val columns = hourlyColumns(week, selectedIndex = 2, showWeek = false)

        assertEquals(listOf(wednesday), columns.days)
        // It is the first column now, so nothing downstream has to reposition it.
        assertEquals(0, columns.selectedIndex)
    }

    @Test
    fun `the whole week is drawn as soon as it is asked for`() {
        val columns = hourlyColumns(week, selectedIndex = 2, showWeek = true)

        assertEquals(week, columns.days)
        assertEquals(2, columns.selectedIndex)
    }

    @Test
    fun `the selected day keeps its place inside the week`() {
        val columns = hourlyColumns(week, selectedIndex = 5, showWeek = true)

        assertEquals(week, columns.days)
        assertEquals(5, columns.selectedIndex)
    }

    @Test
    fun `an index outside the week is clamped`() {
        assertEquals(6, hourlyColumns(week, selectedIndex = 9, showWeek = true).selectedIndex)
        assertEquals(listOf(week.last()), hourlyColumns(week, selectedIndex = 9, showWeek = false).days)
        assertEquals(0, hourlyColumns(week, selectedIndex = -3, showWeek = true).selectedIndex)
    }

    @Test
    fun `an empty week does not blow up`() {
        val columns = hourlyColumns(emptyList(), selectedIndex = 4, showWeek = false)

        assertEquals(emptyList<LocalDate>(), columns.days)
        assertEquals(0, columns.selectedIndex)
    }
}
