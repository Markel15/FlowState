package com.markel.flowstate.feature.calendar.components.hourly

import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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

/** Shorter than a timed chip: the strip should not compete with the timeline. */
private val UntimedLaneHeight = 26.dp
private val UntimedLaneGap = 3.dp

/** Chips shown per day before the gutter chevron expands the strip. */
private const val CollapsedUntimedLimit = 2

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
    var untimedExpanded by rememberSaveable(week.first()) { mutableStateOf(false) }
    val canExpandUntimed = remember(tasksByDate, week) {
        weekHasUntimedOverflow(tasksByDate, week, CollapsedUntimedLimit)
    }
    val untimedLimit = if (untimedExpanded) Int.MAX_VALUE else CollapsedUntimedLimit
    val packedByDate = remember(tasksByDate, week, untimedLimit) {
        week.associateWith { date -> packUntimedColumn(tasksByDate[date].orEmpty(), untimedLimit) }
    }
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
        // The untimed strip is always item 0, even at height 0, so the timeline stays at 1.
        listState.scrollToItem(1, with(density) { target.roundToPx() })
        scrollPositioned = true
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = HourlyUntimedItemKey) {
            WeekUntimedStrip(
                week = week,
                packedByDate = packedByDate,
                gutterWidth = gutterWidth,
                showChevron = canExpandUntimed,
                expanded = untimedExpanded,
                onToggleExpanded = { untimedExpanded = !untimedExpanded },
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
            )
        }
        item(key = HourlyTimelineItemKey) {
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
 * Untimed tasks as a per-day strip above the grid. Two chips per day until
 * the gutter chevron expands the strip; it never opens the day view.
 */
@Composable
private fun WeekUntimedStrip(
    week: List<LocalDate>,
    packedByDate: Map<LocalDate, UntimedColumn>,
    gutterWidth: Dp,
    showChevron: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    val visibleCount = packedByDate.values.sumOf { it.visible.size }
    val stripAlpha by animateFloatAsState(
        targetValue = if (visibleCount > 0) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "untimedStripAlpha",
    )
    val chevronDescription = stringResource(
        if (expanded) R.string.calendar_week_untimed_less_cd
        else R.string.calendar_week_untimed_more_cd,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = stripAlpha }
            .animateContentSize(tween(durationMillis = 220, easing = FastOutSlowInEasing))
            .clipToBounds()
            .padding(
                top = if (visibleCount > 0) 4.dp else 0.dp,
                bottom = if (visibleCount > 0) 8.dp else 0.dp,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Spacer(Modifier.width(gutterWidth))
            week.forEach { date ->
                val packed = packedByDate[date] ?: UntimedColumn(emptyList(), 0)
                WeekUntimedColumn(
                    date = date,
                    packed = packed,
                    onExpand = onToggleExpanded,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(gutterWidth)
                    .fillMaxHeight()
                    .then(
                        if (showChevron) {
                            Modifier
                                .semantics {
                                    contentDescription = chevronDescription
                                    role = Role.Button
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onToggleExpanded,
                                )
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showChevron,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = tween(180)),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.86f, animationSpec = tween(140)),
                ) {
                    UntimedExpandIcon(expanded = expanded)
                }
            }
        }
    }
}

@Composable
private fun WeekUntimedColumn(
    date: LocalDate,
    packed: UntimedColumn,
    onExpand: () -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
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
                    dense = true,
                    textOverflow = TextOverflow.Clip,
                    contentDescription = weekChipDescription(task, date, includeTime = false),
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(UntimedLaneHeight),
                )
            }
            if (packed.overflowCount > 0) {
                UntimedOverflowLabel(
                    count = packed.overflowCount,
                    onClick = onExpand,
                )
            }
        }
    }
}

/** Icon only. The whole gutter is the button. */
@Composable
private fun UntimedExpandIcon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "untimedChevronRotation",
    )
    Icon(
        imageVector = ImageVector.vectorResource(R.drawable.expand_more_24px),
        contentDescription = null,
        modifier = modifier
            .padding(bottom = 2.dp)
            .size(26.dp)
            .graphicsLayer { rotationZ = rotation },
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UntimedOverflowLabel(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.calendar_week_overflow_cd, count)
    Text(
        text = stringResource(R.string.calendar_week_overflow, count),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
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
            // Same edges as the hour card: the column gap stays, the inner inset does not.
            val subWidth = if (columns == 1) {
                cardWidth
            } else {
                ((cardWidth - subGap * (columns - 1)) / columns).coerceAtLeast(1.dp)
            }
            val chipX = WeekColumnGap / 2 + (subWidth + subGap) * placement.column
            HourChip(
                task = task,
                showTime = subWidth >= 140.dp,
                showCheckbox = placement.columnCount <= 2 && subWidth >= 72.dp,
                compact = subWidth < 96.dp,
                textOverflow = TextOverflow.Clip,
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
