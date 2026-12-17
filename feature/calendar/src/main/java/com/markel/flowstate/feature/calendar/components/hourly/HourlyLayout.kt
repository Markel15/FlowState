package com.markel.flowstate.feature.calendar.components.hourly

import com.markel.flowstate.core.domain.Task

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
