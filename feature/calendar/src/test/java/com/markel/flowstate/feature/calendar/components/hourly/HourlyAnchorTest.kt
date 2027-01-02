package com.markel.flowstate.feature.calendar.components.hourly

import com.markel.flowstate.core.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HourlyAnchorTest {

    private fun task(id: Int, minutes: Int? = null) = Task(
        id = id,
        title = "Task $id",
        isDone = false,
        dueTimeMinutes = minutes,
    )

    private val day = LocalDate.of(2026, 3, 18)

    @Test
    fun `today lands one hour above the current time`() {
        val tasks = mapOf(day to listOf(task(1, 9 * 60)))

        assertEquals(
            15 * 60 - 60,
            initialHourlyAnchorMinutes(
                days = listOf(day),
                today = day,
                nowMinutes = 15 * 60,
                tasksByDate = tasks,
            ),
        )
    }

    @Test
    fun `today never lands above midnight`() {
        assertEquals(
            0,
            initialHourlyAnchorMinutes(
                days = listOf(day),
                today = day,
                nowMinutes = 10,
                tasksByDate = emptyMap(),
            ),
        )
    }

    @Test
    fun `a week containing today is anchored on the current time`() {
        val week = (0L..6L).map { day.plusDays(it) }

        assertEquals(
            10 * 60 - 60,
            initialHourlyAnchorMinutes(
                days = week,
                today = day.plusDays(3),
                nowMinutes = 10 * 60,
                tasksByDate = mapOf(day to listOf(task(1, 8 * 60))),
            ),
        )
    }

    @Test
    fun `another day lands above its first timed task`() {
        val other = day.plusDays(1)
        val tasks = mapOf(other to listOf(task(1, 9 * 60), task(2, 11 * 60)))

        assertEquals(
            9 * 60 - 60,
            initialHourlyAnchorMinutes(
                days = listOf(other),
                today = day,
                nowMinutes = 15 * 60,
                tasksByDate = tasks,
            ),
        )
    }

    @Test
    fun `another day without timed tasks lands at midnight`() {
        val other = day.plusDays(1)
        val tasks = mapOf(other to listOf(task(1), task(2)))

        assertEquals(
            0,
            initialHourlyAnchorMinutes(
                days = listOf(other),
                today = day,
                nowMinutes = 15 * 60,
                tasksByDate = tasks,
            ),
        )
    }

    @Test
    fun `an early first task never lands above midnight`() {
        val other = day.plusDays(1)
        val tasks = mapOf(other to listOf(task(1, 10)))

        assertEquals(
            0,
            initialHourlyAnchorMinutes(
                days = listOf(other),
                today = day,
                nowMinutes = 0,
                tasksByDate = tasks,
            ),
        )
    }

    @Test
    fun `the anchor is clamped to the last scrollable hour`() {
        val other = day.plusDays(1)
        val tasks = mapOf(other to listOf(task(1, 23 * 60 + 55)))

        // The app leads by 60 minutes, which can no longer overshoot 23:00:
        // the latest possible first task is 23:59, and 1439 - 60 is 1379, below
        // MaxHourlyAnchorMinute (1380). The clamp still has to exist for
        // callers that lead less, so this test drives it with a short lead
        // instead of loosening the clamp in the app.
        assertEquals(
            MaxHourlyAnchorMinute,
            initialHourlyAnchorMinutes(
                days = listOf(other),
                today = day,
                nowMinutes = 0,
                tasksByDate = tasks,
                taskLeadMinutes = 30,
            ),
        )
    }
}
