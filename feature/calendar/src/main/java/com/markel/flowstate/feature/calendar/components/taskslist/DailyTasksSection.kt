package com.markel.flowstate.feature.calendar.components.taskslist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.domain.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import androidx.compose.ui.platform.LocalLocale
import java.time.temporal.WeekFields

private const val DAYS_AHEAD = 180
private val DAY_COLUMN_WIDTH = 56.dp
private val firstDayOfWeek: DayOfWeek
    get() = WeekFields.of(Locale.getDefault()).firstDayOfWeek

private data class WeekBlock(
    val weekKey: String,
    val label: String,
    val days: List<DayBlock>
)

private data class DayBlock(
    val date: LocalDate,
    val tasks: List<Task>,
    val isFirstOfMonth: Boolean = false
)

@Composable
fun DailyTasksSection(
    startDate: LocalDate,
    tasksByDate: Map<LocalDate, List<Task>>,
    listState: LazyListState,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    today: LocalDate = LocalDate.now()
) {
    val weeks = remember(startDate, tasksByDate) {
        buildWeekBlocks(startDate, tasksByDate)
    }

    /*
     * One LazyListState per selected day.
     *
     * A brand-new state starts with index 0 and no known key, so it measures
     * at the top on its very first frame: no re-anchoring, no flash, and no
     * need for scroll corrections.
     *
     * rememberSaveable keeps both properties while making the position survive
     * leaving the screen (e.g. opening the task editor and coming back):
     * - startDate is an input, so selecting another day still builds a fresh
     *   state at index 0, exactly as before to avoid clunky scrolls.
     * - the stored value is LazyListState.Saver, i.e. two Ints. When the state
     *   is restored it is created AT the saved position, so the list measures
     *   once instead of laying out at the top and jumping afterward.
     */
    val dayListState: LazyListState = rememberSaveable(startDate, saver = LazyListState.Saver) {
        LazyListState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
    }

    /*
     * The list state is hoisted from CalendarScreen only to drive the FAB
     * visibility. Mirror the visible list's position into it so that logic
     * keeps working.
     */
    LaunchedEffect(dayListState, listState) {
        snapshotFlow {
            dayListState.firstVisibleItemIndex to dayListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            listState.requestScrollToItem(index, offset)
        }
    }

    LazyColumn(
        state = dayListState,
        contentPadding = PaddingValues(bottom = 60.dp, top = 8.dp)
    ) {
        weeks.forEach { week ->
            item(key = "week_${week.weekKey}") {
                WeekSection(
                    week = week,
                    today = today,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick
                )
            }
        }
    }
}

// ── Week section ──────────────────────────────────────────────────────────────

@Composable
private fun WeekSection(
    week: WeekBlock,
    today: LocalDate,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left column spacer — keeps week label aligned with task cards
            Spacer(modifier = Modifier.width(DAY_COLUMN_WIDTH))
            // Week label sits directly above its day rows, in the same column as the cards
            Text(
                text = week.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }

        week.days.forEach { day ->
            if (day.isFirstOfMonth) {
                MonthBanner(day.date)
            }

            if (day.tasks.isNotEmpty()) {
                DayRow(
                    day = day,
                    today = today,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick
                )
            }
        }
        Spacer(modifier = Modifier.height(4.5.dp))
    }
}

// ── Day row ───────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayRow(
    day: DayBlock,
    today: LocalDate,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit
) {
    val isToday = day.date == today

    Row(
        modifier = Modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Left column: abbrev + number
        Column(
            modifier = Modifier.width(DAY_COLUMN_WIDTH),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = day.date.dayOfWeek
                    .getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale)
                    .replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = if (isToday) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (isToday) MaterialTheme.colorScheme.primary
                                else androidx.compose.ui.graphics.Color.Transparent,
                        shape = MaterialShapes.Pill.toShape()
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Normal
                    ),
                    color = if (isToday) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Right column: task cards
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            day.tasks.forEach { task ->
                InteractiveTaskRow(
                    task = task,
                    today = today,
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) }
                )
            }
        }
    }
}

// ── Data building ─────────────────────────────────────────────────────────────

private fun buildWeekBlocks(
    startDate: LocalDate,
    tasksByDate: Map<LocalDate, List<Task>>
): List<WeekBlock> {
    val endDate = startDate.plusDays(DAYS_AHEAD.toLong())
    val blocks = mutableListOf<WeekBlock>()
    var weekStart = startDate.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

    while (weekStart <= endDate) {
        val days = (0L..6L).map { offset ->
            val dayDate = weekStart.plusDays(offset)
            val tasks = tasksByDate[dayDate] ?: emptyList()

            DayBlock(
                date = dayDate,
                tasks = tasks,
                isFirstOfMonth = dayDate.dayOfMonth == 1
            )
        }.filter { it.date in startDate..endDate }

        if (days.isNotEmpty()) {
            blocks.add(
                WeekBlock(
                    weekKey = weekKeyFor(weekStart),
                    label = buildWeekLabel(weekStart, weekStart.plusDays(6)),
                    days = days
                )
            )
        }
        weekStart = weekStart.plusWeeks(1)
    }
    return blocks
}

private fun buildWeekLabel(weekStart: LocalDate, weekEnd: LocalDate): String {
    val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val end = if (weekStart.month == weekEnd.month) weekEnd.dayOfMonth.toString()
    else weekEnd.format(fmt)
    return "${weekStart.format(fmt)} – $end"
}

private fun weekKeyFor(date: LocalDate): String =
    date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).toString()