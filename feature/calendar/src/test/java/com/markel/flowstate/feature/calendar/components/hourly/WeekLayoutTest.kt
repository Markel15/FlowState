package com.markel.flowstate.feature.calendar.components.hourly

import com.markel.flowstate.core.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WeekLayoutTest {

    private fun task(id: Int, minutes: Int? = null) = Task(
        id = id,
        title = "Task $id",
        isDone = false,
        dueTimeMinutes = minutes,
    )

    @Test
    fun `monday-first week starts on monday and contains the anchor`() {
        val anchor = LocalDate.of(2026, 3, 18) // Wednesday
        val week = weekDates(anchor, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 3, 16), week.first())
        assertEquals(LocalDate.of(2026, 3, 22), week.last())
        assertEquals(DayOfWeek.MONDAY, week.first().dayOfWeek)
        assertTrue(anchor in week)
    }

    @Test
    fun `sunday-first week differs from monday-first on the same date`() {
        val date = LocalDate.of(2026, 1, 1) // Thursday
        val monday = weekDates(date, DayOfWeek.MONDAY)
        val sunday = weekDates(date, DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2025, 12, 29), monday.first())
        assertEquals(LocalDate.of(2026, 1, 4), monday.last())
        assertEquals(LocalDate.of(2025, 12, 28), sunday.first())
        assertEquals(LocalDate.of(2026, 1, 3), sunday.last())
    }

    @Test
    fun `week crosses the year boundary`() {
        val week = weekDates(LocalDate.of(2025, 12, 31), DayOfWeek.MONDAY)
        assertEquals(
            listOf(
                LocalDate.of(2025, 12, 29),
                LocalDate.of(2025, 12, 30),
                LocalDate.of(2025, 12, 31),
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 2),
                LocalDate.of(2026, 1, 3),
                LocalDate.of(2026, 1, 4),
            ),
            week,
        )
    }

    @Test
    fun `leap day stays inside its monday-first week`() {
        val week = weekDates(LocalDate.of(2024, 2, 29), DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2024, 2, 26), week.first())
        assertEquals(LocalDate.of(2024, 3, 3), week.last())
        assertEquals(LocalDate.of(2024, 2, 29), week[3])
        assertEquals(7, week.distinct().size)
    }

    @Test
    fun `sunday anchor with monday-first starts on the previous monday`() {
        val week = weekDates(LocalDate.of(2026, 3, 22), DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 3, 16), week.first())
        assertEquals(LocalDate.of(2026, 3, 22), week.last())
    }

    @Test
    fun `every day of a week resolves to that same week`() {
        val week = weekDates(LocalDate.of(2026, 8, 15), DayOfWeek.MONDAY)
        for (day in week) {
            assertEquals(week, weekDates(day, DayOfWeek.MONDAY))
        }
    }

    @Test
    fun `week is seven consecutive days for every first-day-of-week`() {
        val date = LocalDate.of(2026, 8, 15)
        for (first in DayOfWeek.values()) {
            val week = weekDates(date, first)
            assertEquals(7, week.size)
            assertEquals(first, week.first().dayOfWeek)
            assertTrue(date in week)
            for (i in 0..6) {
                assertEquals(week.first().plusDays(i.toLong()), week[i])
            }
        }
    }

    @Test
    fun `untimed packing keeps two chips and reports the hidden count`() {
        val tasks = listOf(task(1), task(2), task(3), task(4), task(5, minutes = 540))
        val packed = packUntimedColumn(tasks)
        assertEquals(listOf(1, 2), packed.visible.map { it.id })
        assertEquals(2, packed.overflowCount)
    }

    @Test
    fun `a higher limit shows more untimed chips without dropping order`() {
        val tasks = listOf(task(1), task(2), task(3), task(4), task(5, minutes = 540))
        val packed = packUntimedColumn(tasks, maxChips = 4)
        assertEquals(listOf(1, 2, 3, 4), packed.visible.map { it.id })
        assertEquals(0, packed.overflowCount)
    }

    @Test
    fun `overflow is reported only for a day past the collapsed limit`() {
        val monday = LocalDate.of(2026, 3, 16)
        val tuesday = monday.plusDays(1)
        val tasks = mapOf(
            monday to listOf(task(1), task(2)),
            tuesday to listOf(task(3), task(4), task(5)),
        )
        val days = listOf(monday, tuesday)
        assertTrue(weekHasUntimedOverflow(tasks, days))
        assertFalse(weekHasUntimedOverflow(tasks, listOf(monday)))
        assertTrue(weekHasUntimed(tasks, days))
        assertFalse(weekHasUntimed(mapOf(monday to listOf(task(9, 540))), days))
    }

    @Test
    fun `two or fewer untimed tasks have no overflow lane`() {
        assertEquals(0, packUntimedColumn(listOf(task(1))).overflowCount)
        assertEquals(2, packUntimedColumn(listOf(task(1), task(2))).visible.size)
        assertEquals(0, packUntimedColumn(listOf(task(1), task(2))).overflowCount)
    }

    @Test
    fun `timed tasks never occupy an untimed lane`() {
        val packed = packUntimedColumn(listOf(task(1, 540), task(2, 600), task(3, null)))
        assertEquals(listOf(3), packed.visible.map { it.id })
        assertEquals(0, packed.overflowCount)
    }

    @Test
    fun `empty day packs to nothing`() {
        val packed = packUntimedColumn(emptyList())
        assertTrue(packed.visible.isEmpty())
        assertEquals(0, packed.overflowCount)
    }

    @Test
    fun `first timed minute ignores untimed, out of range and other days`() {
        val monday = LocalDate.of(2026, 3, 16)
        val tuesday = monday.plusDays(1)
        val outside = monday.plusDays(8)
        val tasks = mapOf(
            monday to listOf(task(1, null), task(2, -1), task(3, 900)),
            tuesday to listOf(task(4, 480)),
            outside to listOf(task(5, 60)),
        )
        assertEquals(480, firstTimedMinute(tasks, listOf(monday, tuesday)))
        assertNull(firstTimedMinute(tasks, listOf(monday.plusDays(2))))
    }
}
