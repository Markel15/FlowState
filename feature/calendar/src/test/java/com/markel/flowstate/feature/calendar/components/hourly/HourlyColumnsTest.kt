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
        val columns = hourlyColumns(week, selectedIndex = 2, progress = 0f)

        assertEquals(listOf(wednesday), columns.days)
        // It is the first column now, so nothing downstream has to reposition it.
        assertEquals(0, columns.selectedIndex)
    }

    @Test
    fun `the moment the morph starts the whole week is drawn`() {
        val columns = hourlyColumns(week, selectedIndex = 2, progress = 0.001f)

        assertEquals(week, columns.days)
        assertEquals(2, columns.selectedIndex)
    }

    @Test
    fun `the week layout draws the whole week`() {
        val columns = hourlyColumns(week, selectedIndex = 5, progress = 1f)

        assertEquals(week, columns.days)
        assertEquals(5, columns.selectedIndex)
    }

    @Test
    fun `an index outside the week is clamped`() {
        assertEquals(6, hourlyColumns(week, selectedIndex = 9, progress = 1f).selectedIndex)
        assertEquals(listOf(week.last()), hourlyColumns(week, selectedIndex = 9, progress = 0f).days)
        assertEquals(0, hourlyColumns(week, selectedIndex = -3, progress = 1f).selectedIndex)
    }

    @Test
    fun `an empty week does not blow up`() {
        val columns = hourlyColumns(emptyList(), selectedIndex = 4, progress = 0f)

        assertEquals(emptyList<LocalDate>(), columns.days)
        assertEquals(0, columns.selectedIndex)
    }
}
