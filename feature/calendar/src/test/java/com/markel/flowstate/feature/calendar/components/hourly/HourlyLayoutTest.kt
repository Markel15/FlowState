package com.markel.flowstate.feature.calendar.components.hourly

import com.markel.flowstate.core.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HourlyLayoutTest {

    private fun task(id: Int, minutes: Int?) = Task(
        id = id,
        title = "Task $id",
        isDone = false,
        dueTimeMinutes = minutes,
    )

    private fun layout(vararg tasks: Task, chipDuration: Float = 30f) =
        positionTimedTasks(tasks.toList(), chipDuration)

    @Test
    fun `untimed tasks are excluded from the grid layout`() {
        val result = layout(task(1, null), task(2, 540), task(3, null))
        assertEquals(listOf(2), result.map { it.taskId })
    }

    @Test
    fun `tasks are laid out in time order regardless of input order`() {
        val result = layout(task(1, 900), task(2, 540), task(3, 720))
        assertEquals(listOf(540, 720, 900), result.map { it.startMinutes })
    }

    @Test
    fun `five tasks in the same slot get five side-by-side columns`() {
        val result = layout(
            task(1, 540), task(2, 540), task(3, 540), task(4, 540), task(5, 540),
        )
        assertEquals(5, result.size)
        assertTrue(result.all { it.columnCount == 5 })
        assertEquals((0..4).toSet(), result.map { it.column }.toSet())
    }

    @Test
    fun `sequential tasks reuse the same column`() {
        // 09:00 (ends ~09:30 with the chip estimate) and 09:40 don't overlap.
        val result = layout(task(1, 540), task(2, 580))
        assertTrue(result.all { it.columnCount == 1 })
        assertTrue(result.all { it.column == 0 })
    }

    @Test
    fun `tasks overlapping across an hour boundary share one cluster`() {
        // 09:50 (ends ~10:20) overlaps 10:00 → two columns in one cluster.
        val result = layout(task(1, 590), task(2, 600))
        assertEquals(listOf(0, 1), result.map { it.column })
        assertTrue(result.all { it.columnCount == 2 })
    }

    @Test
    fun `tasks in different hours are separate clusters`() {
        val result = layout(task(1, 540), task(2, 660))
        assertTrue(result.all { it.columnCount == 1 })
        assertTrue(result.all { it.column == 0 })
    }

    @Test
    fun `cluster width drives the checkbox rule input`() {
        // Three at the same time → columnCount 3 → DayGrid hides the checkbox.
        val result = layout(task(1, 540), task(2, 540), task(3, 540))
        assertTrue(result.all { it.columnCount == 3 })
        // Two only → checkbox stays.
        val two = layout(task(1, 540), task(2, 540))
        assertTrue(two.all { it.columnCount == 2 })
    }

    @Test
    fun `times out of range are ignored`() {
        val result = layout(task(1, -5), task(2, 1440), task(3, 0))
        assertEquals(listOf(3), result.map { it.taskId })
    }
}
