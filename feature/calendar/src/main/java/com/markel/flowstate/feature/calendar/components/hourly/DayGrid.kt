package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.domain.Task
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds

/**
 * Day view content.
 *
 * Mounted INSIDE the shared scaffold of
 * [com.markel.flowstate.feature.calendar.components.CalendarContent]:
 * same header, same CollapsibleCalendar, and same `listState` as the
 * agenda, so switching List ↔ Day only swaps this body (no flickering)
 * and scroll-driven collapsing behaves identically.
 */
@Composable
fun DayGrid(
    tasks: List<Task>,
    listState: LazyListState,
    selectedDate: LocalDate,
    today: LocalDate,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourlyHourHeight,
    gutterWidth: Dp = HourlyGutterWidth,
) {
    val untimed = tasks.filter { it.dueTimeMinutes == null }
    val tasksByDate = remember(tasks, selectedDate) { mapOf(selectedDate to tasks) }

    // Clock for the now line (ticks once a minute).
    var nowMinutes by remember { mutableIntStateOf(LocalTime.now().toSecondOfDay() / 60) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L.milliseconds)
            nowMinutes = LocalTime.now().toSecondOfDay() / 60
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = HourlyUntimedItemKey) {
            if (untimed.isNotEmpty()) {
                NoHourSection(
                    tasks = untimed,
                    gutterWidth = gutterWidth,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                )
            }
        }
        item(key = HourlyTimelineItemKey) {
            HourlyGrid(
                days = listOf(selectedDate),
                tasksByDate = tasksByDate,
                today = today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                progress = 0f,
            )
        }
    }
}

/**
 * First section of the grid: all untimed tasks as compact chips, aligned
 * to the timeline content column — the same 4 dp the hour cards keep on
 * each side.
 */
@Composable
private fun NoHourSection(
    tasks: List<Task>,
    gutterWidth: Dp,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Preserve the empty time gutter so untimed chips align with the grid.
        Box(modifier = Modifier.width(gutterWidth))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = DayCellInsetDp.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tasks.forEach { task ->
                HourChip(
                    task = task,
                    showTime = false,
                    showCheckbox = true,
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) },
                )
            }
        }
    }
}