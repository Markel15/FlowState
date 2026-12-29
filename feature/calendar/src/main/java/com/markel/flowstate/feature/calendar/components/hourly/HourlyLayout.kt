package com.markel.flowstate.feature.calendar.components.hourly

import com.markel.flowstate.core.domain.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Layout logic for the day grid (no Compose, fully unit-testable).
 *
 * Tasks that share visual space are grouped into *clusters* (interval
 * overlap, using an estimated chip duration since real durations don't
 * exist yet), and inside each cluster tasks are greedily assigned to
 * lateral columns.
 *
 * When real `duration` exists, only the overlap estimate has to change;
 * the clustering/columns algorithm stays.
 */
internal data class PositionedTask(
    val taskId: Int,
    val startMinutes: Int,
    /** Zero-based column inside its cluster. */
    val column: Int,
    /** How many columns the cluster occupies (drives chip width + checkbox rule). */
    val columnCount: Int,
)

/**
 * Positions the timed tasks of one day.
 *
 * @param tasks tasks of the selected date (untimed ones are ignored).
 * @param chipDurationMinutes estimated chip height expressed in minutes
 *        (`chipHeightDp / hourHeightDp * 60`) — used to detect overlap.
 * @return one entry per timed task, ordered by time.
 */
internal fun positionTimedTasks(
    tasks: List<Task>,
    chipDurationMinutes: Float,
): List<PositionedTask> {
    val duration = chipDurationMinutes.coerceAtLeast(0.1f)
    val timed = tasks
        .filter { it.dueTimeMinutes != null && it.dueTimeMinutes in 0..1439 }
        .sortedWith(compareBy({ it.dueTimeMinutes!! }, { it.id }))

    if (timed.isEmpty()) return emptyList()

    val result = ArrayList<PositionedTask>(timed.size)
    val cluster = ArrayList<Task>()
    var clusterEnd = 0f

    fun flushCluster() {
        if (cluster.isEmpty()) return
        // Greedy column packing: first column whose last task ends at or
        // before this task's start, otherwise a new column.
        val columnEnds = ArrayList<Float>()
        val assigned = ArrayList<Pair<Task, Int>>(cluster.size)
        for (task in cluster) {
            val start = task.dueTimeMinutes!!.toFloat()
            val end = start + duration
            var column = columnEnds.indexOfFirst { it <= start + 0.001f }
            if (column < 0) {
                columnEnds.add(end)
                column = columnEnds.lastIndex
            } else {
                columnEnds[column] = end
            }
            assigned.add(task to column)
        }
        val columnCount = columnEnds.size
        for ((task, column) in assigned) {
            result.add(
                PositionedTask(
                    taskId = task.id,
                    startMinutes = task.dueTimeMinutes!!,
                    column = column,
                    columnCount = columnCount,
                )
            )
        }
        cluster.clear()
    }

    for (task in timed) {
        val start = task.dueTimeMinutes!!.toFloat()
        // A task that starts at or after the cluster's visual end opens a
        // new cluster; anything intersecting joins the current one.
        if (cluster.isNotEmpty() && start >= clusterEnd) {
            flushCluster()
        }
        cluster.add(task)
        clusterEnd = maxOf(clusterEnd, start + duration)
    }
    flushCluster()

    return result
}

/**
 * Columns the hourly grid has to draw.
 *
 * Resting on the day layout only the selected day exists.
 * The whole week is only needed while the morph between the two layouts is in
 * flight, which is the one moment those six columns have width.
 */
internal data class HourlyColumns(
    val days: List<LocalDate>,
    val selectedIndex: Int,
)

internal fun hourlyColumns(
    week: List<LocalDate>,
    selectedIndex: Int,
    progress: Float,
): HourlyColumns {
    if (week.isEmpty()) return HourlyColumns(emptyList(), 0)
    val selected = selectedIndex.coerceIn(0, week.lastIndex)
    return if (progress <= 0f) {
        HourlyColumns(listOf(week[selected]), 0)
    } else {
        HourlyColumns(week, selected)
    }
}

/**
 * The seven dates of the week that contains [date], starting on
 * [firstDayOfWeek]. Same alignment the collapsible calendar uses
 * (`previousOrSame`), so the grid columns and the week strip name the
 * same days.
 */
internal fun weekDates(date: LocalDate, firstDayOfWeek: DayOfWeek): List<LocalDate> {
    val start = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    return List(7) { start.plusDays(it.toLong()) }
}

/**
 * Untimed tasks of one day, packed for the week strip.
 *
 * At most [maxChips] chips are shown. [UntimedColumn.overflowCount] is the
 * number still hidden (not the total).
 */
internal data class UntimedColumn(
    val visible: List<Task>,
    val overflowCount: Int,
)

internal fun packUntimedColumn(
    tasks: List<Task>,
    maxChips: Int = 2,
): UntimedColumn {
    val limit = maxChips.coerceAtLeast(1)
    val untimed = tasks.filter { it.dueTimeMinutes == null }
    if (untimed.size <= limit) return UntimedColumn(untimed, overflowCount = 0)
    return UntimedColumn(
        visible = untimed.take(limit),
        overflowCount = untimed.size - limit,
    )
}

/** True when any day in [days] has a task without a time. */
internal fun weekHasUntimed(
    tasksByDate: Map<LocalDate, List<Task>>,
    days: List<LocalDate>,
): Boolean = days.any { day ->
    tasksByDate[day].orEmpty().any { it.dueTimeMinutes == null }
}

/** True when any day in [days] has more untimed tasks than the collapsed strip shows. */
internal fun weekHasUntimedOverflow(
    tasksByDate: Map<LocalDate, List<Task>>,
    days: List<LocalDate>,
    collapsedLimit: Int = 2,
): Boolean {
    val limit = collapsedLimit.coerceAtLeast(1)
    return days.any { day ->
        tasksByDate[day].orEmpty().count { it.dueTimeMinutes == null } > limit
    }
}

/** Earliest valid planned time in [days], or null when none of them have one. */
internal fun firstTimedMinute(
    tasksByDate: Map<LocalDate, List<Task>>,
    days: List<LocalDate>,
): Int? {
    var earliest: Int? = null
    for (day in days) {
        for (task in tasksByDate[day].orEmpty()) {
            val minutes = task.dueTimeMinutes ?: continue
            if (minutes !in 0..1439) continue
            val current = earliest
            if (current == null || minutes < current) earliest = minutes
        }
    }
    return earliest
}

/**
 * Stable keys of the two items every hourly list emits, in this order:
 * the untimed strip (index 0) and the 24 h timeline (index 1).
 */
internal const val HourlyUntimedItemKey = "hourly-untimed"
internal const val HourlyTimelineItemKey = "hourly-timeline"

/** The timeline is always index 1: the untimed item is emitted even when empty. */
internal const val HourlyTimelineItemIndex = 1

/** Latest minute worth scrolling to (23:00). */
internal const val MaxHourlyAnchorMinute = 23 * 60

/**
 * Minute of the day that should sit at the top of the viewport the first time
 * an hourly view is shown: the current hour for today, otherwise a bit above
 * the first planned task.
 */
internal fun initialHourlyAnchorMinutes(
    days: List<LocalDate>,
    today: LocalDate,
    nowMinutes: Int,
    tasksByDate: Map<LocalDate, List<Task>>,
    nowLeadMinutes: Int = 60,
    taskLeadMinutes: Int = 60,
): Int {
    val target = if (today in days) {
        nowMinutes - nowLeadMinutes
    } else {
        val firstTask = firstTimedMinute(tasksByDate, days) ?: return 0
        firstTask - taskLeadMinutes
    }
    return target.coerceIn(0, MaxHourlyAnchorMinute)
}
