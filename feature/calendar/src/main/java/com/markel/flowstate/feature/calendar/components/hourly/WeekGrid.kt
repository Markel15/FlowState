package com.markel.flowstate.feature.calendar.components.hourly

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds

/**
 * Gap between day columns. Split evenly on each side of a column so the
 * card center stays on the calendar day's center.
 */
private val WeekColumnGap = 3.dp

/** Independent cards. 8 dp matches the chip corner and the day grid's inner radius. */
private val WeekCellRadius = 8.dp

/** Matches the day grid's cell inset so the hour rhythm doesn't jump. */
private val WeekCellVerticalInset = 2.dp

private val WeekChipInset = 3.dp

/** Two chips + the «+N» lane, kept short so the timeline stays the focus. */
private val UntimedLaneHeight = 40.dp
private val UntimedLaneGap = 4.dp

/**
 * Week view content.
 *
 * The weekday row and the calendar are inset by [HourlyGutterWidth] from
 * [com.markel.flowstate.feature.calendar.components.CalendarContent] so
 * these seven columns line up with that row.
 */
@Composable
fun WeekGrid(
    tasksByDate: Map<LocalDate, List<Task>>,
    listState: LazyListState,
    selectedDate: LocalDate,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourlyHourHeight,
    gutterWidth: Dp = HourlyGutterWidth,
) {
    val week = remember(selectedDate, firstDayOfWeek) {
        weekDates(selectedDate, firstDayOfWeek)
    }
    val chipHeight = HourlyChipHeight
    val chipDurationMinutes = chipHeight.value / hourHeight.value * 60f
    val placementsByDate = remember(tasksByDate, week, chipDurationMinutes) {
        week.associateWith { date ->
            positionTimedTasks(tasksByDate[date].orEmpty(), chipDurationMinutes)
                .associateBy { it.taskId }
        }
    }
    val packedByDate = remember(tasksByDate, week) {
        week.associateWith { date -> packUntimedColumn(tasksByDate[date].orEmpty()) }
    }
    val hasUntimed = packedByDate.values.any { it.visible.isNotEmpty() }

    var nowMinutes by remember { mutableIntStateOf(LocalTime.now().toSecondOfDay() / 60) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L.milliseconds)
            nowMinutes = LocalTime.now().toSecondOfDay() / 60
        }
    }

    var scrollPositioned by rememberSaveable {
        mutableStateOf(false)
    }
    val density = LocalDensity.current
    LaunchedEffect(selectedDate) {
        if (scrollPositioned) return@LaunchedEffect
        val target: Dp = if (today in week) {
            hourHeight * (nowMinutes / 60f) - 60.dp
        } else {
            val firstTask = firstTimedMinute(tasksByDate, week)
            if (firstTask != null) {
                hourHeight * ((firstTask - 45).coerceAtLeast(0) / 60f) - 40.dp
            } else {
                0.dp
            }
        }.coerceAtLeast(0.dp)
        val timelineIndex = if (hasUntimed) 1 else 0
        listState.scrollToItem(timelineIndex, with(density) { target.roundToPx() })
        scrollPositioned = true
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        if (hasUntimed) {
            item(key = "week-without-hour") {
                WeekUntimedStrip(
                    week = week,
                    packedByDate = packedByDate,
                    gutterWidth = gutterWidth,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                    onOpenDay = onOpenDay,
                )
            }
        }
        item(key = "week-timeline") {
            WeekTimeline(
                week = week,
                tasksByDate = tasksByDate,
                placementsByDate = placementsByDate,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                chipHeight = chipHeight,
                today = today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
            )
        }
    }
}

/**
 * Untimed tasks as a per-day strip above the grid. Two chips and a «+N»
 * lane at most; «+N» opens that day so the rest are reachable.
 */
@Composable
private fun WeekUntimedStrip(
    week: List<LocalDate>,
    packedByDate: Map<LocalDate, UntimedColumn>,
    gutterWidth: Dp,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(gutterWidth)
                .padding(start = 4.dp, end = 6.dp, top = 6.dp),
            contentAlignment = Alignment.TopEnd,
        ) {
            Text(
                text = stringResource(R.string.calendar_sin_hora),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        week.forEach { date ->
            val packed = packedByDate[date] ?: UntimedColumn(emptyList(), 0)
            WeekUntimedColumn(
                date = date,
                packed = packed,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                onOpenDay = onOpenDay,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WeekUntimedColumn(
    date: LocalDate,
    packed: UntimedColumn,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val cardWidth = maxWidth - WeekColumnGap
        val compact = cardWidth < 96.dp
        val showCheckbox = cardWidth >= 72.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WeekColumnGap / 2),
            verticalArrangement = Arrangement.spacedBy(UntimedLaneGap),
        ) {
            packed.visible.forEach { task ->
                HourChip(
                    task = task,
                    showTime = false,
                    showCheckbox = showCheckbox,
                    compact = compact,
                    contentDescription = weekChipDescription(task, date, includeTime = false),
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) },
                    modifier = Modifier.height(UntimedLaneHeight),
                )
            }
            if (packed.overflowCount > 0) {
                OverflowChip(
                    count = packed.overflowCount,
                    date = date,
                    onClick = { onOpenDay(date) },
                )
            }
        }
    }
}

@Composable
private fun OverflowChip(
    count: Int,
    date: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    val dayLabel = date.format(DateTimeFormatter.ofPattern("EEEE d", locale))
    val description = stringResource(R.string.calendar_week_overflow_cd, count, dayLabel)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(UntimedLaneHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.calendar_week_overflow, count),
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WeekTimeline(
    week: List<LocalDate>,
    tasksByDate: Map<LocalDate, List<Task>>,
    placementsByDate: Map<LocalDate, Map<Int, PositionedTask>>,
    hourHeight: Dp,
    gutterWidth: Dp,
    chipHeight: Dp,
    today: LocalDate,
    nowMinutes: Int,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(hourHeight * 24 + 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.width(gutterWidth)) {
            repeat(24) { hour ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(hourHeight),
                ) {
                    Text(
                        text = hourLabel(hour),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 4.dp, top = 2.dp)
                            .width((gutterWidth - 14.dp).coerceAtLeast(24.dp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
        week.forEachIndexed { index, date ->
            WeekDayColumn(
                date = date,
                isFirstDay = index == 0,
                isLastDay = index == week.lastIndex,
                tasks = tasksByDate[date].orEmpty(),
                placements = placementsByDate[date].orEmpty(),
                hourHeight = hourHeight,
                chipHeight = chipHeight,
                showNowLine = date == today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

/**
 * One day of the week: hour cards as the background, timed chips in lateral
 * columns when they overlap, and the now line when this day is today.
 */
@Composable
private fun WeekDayColumn(
    date: LocalDate,
    tasks: List<Task>,
    isFirstDay: Boolean,
    isLastDay: Boolean,
    placements: Map<Int, PositionedTask>,
    hourHeight: Dp,
    chipHeight: Dp,
    showNowLine: Boolean,
    nowMinutes: Int,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val cardWidth = (maxWidth - WeekColumnGap).coerceAtLeast(0.dp)
        val usable = (cardWidth - WeekChipInset * 2).coerceAtLeast(0.dp)
        val subGap = 1.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(24) { hour ->
                val outerRadius = 12.dp
                val shape = RoundedCornerShape(
                    topStart = if (hour == 0 && isFirstDay) outerRadius else WeekCellRadius,
                    topEnd = if (hour == 0 && isLastDay) outerRadius else WeekCellRadius,
                    bottomStart = if (hour == 23 && isFirstDay) outerRadius else WeekCellRadius,
                    bottomEnd = if (hour == 23 && isLastDay) outerRadius else WeekCellRadius,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(hourHeight)
                        .padding(
                            horizontal = WeekColumnGap / 2,
                            vertical = WeekCellVerticalInset,
                        )
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }

        if (showNowLine) {
            val markerColor = MaterialTheme.colorScheme.onSurface
            val nowOffset = hourHeight * (nowMinutes / 60f)
            val lineX = WeekColumnGap / 2
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = lineX, y = nowOffset)
                    .width(cardWidth)
                    .height(HourlyNowLineHeight)
                    .background(markerColor)
                    .zIndex(4f),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = lineX - HourlyNowDotSize / 2,
                        y = nowOffset + (HourlyNowLineHeight - HourlyNowDotSize) / 2f,
                    )
                    .size(HourlyNowDotSize)
                    .background(markerColor, CircleShape)
                    .zIndex(5f),
            )
        }

        tasks.forEach { task ->
            val placement = placements[task.id] ?: return@forEach
            val columns = placement.columnCount.coerceAtLeast(1)
            val subWidth = if (columns == 1) {
                usable
            } else {
                ((usable - subGap * (columns - 1)) / columns).coerceAtLeast(1.dp)
            }
            val chipX = WeekColumnGap / 2 + WeekChipInset +
                (subWidth + subGap) * placement.column
            HourChip(
                task = task,
                showTime = subWidth >= 140.dp,
                showCheckbox = placement.columnCount <= 2 && subWidth >= 72.dp,
                compact = subWidth < 96.dp,
                contentDescription = weekChipDescription(task, date, includeTime = true),
                onToggle = { onTaskToggle(task) },
                onClick = { onTaskClick(task.id) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = chipX,
                        y = hourHeight * (placement.startMinutes / 60f) + WeekCellVerticalInset,
                    )
                    .width(subWidth.coerceAtLeast(1.dp))
                    .height(chipHeight)
                    .zIndex(2f),
            )
        }
    }
}

/** Title, day, planned time and done state — the time is usually hidden in a narrow column. */
@Composable
private fun weekChipDescription(task: Task, date: LocalDate, includeTime: Boolean): String {
    val locale = LocalLocale.current.platformLocale
    val day = date.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
    val planned = if (includeTime) {
        task.dueTimeMinutes?.takeIf { it in 0..1439 }?.let { minutes ->
            val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
            val time = LocalTime.of(minutes / 60, minutes % 60)
                .format(DateTimeFormatter.ofPattern(pattern))
            stringResource(R.string.task_planned_time, time)
        }
    } else {
        null
    }
    val done = if (task.isDone) stringResource(R.string.calendar_task_done) else null
    return listOfNotNull(task.title, day, planned, done).joinToString(", ")
}
