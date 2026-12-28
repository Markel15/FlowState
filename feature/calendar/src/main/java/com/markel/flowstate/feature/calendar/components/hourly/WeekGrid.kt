package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds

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
 *
 * The scrollable list has two items: the untimed strip and the timeline. The
 * timeline itself is [HourlyGrid] with the seven days of the week and
 * `progress = 1f`.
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
            HourlyGrid(
                days = week,
                tasksByDate = tasksByDate,
                today = today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                progress = 1f,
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
        val cardWidth = maxWidth - HourColumnGapDp.dp
        val compact = cardWidth < 96.dp
        val showCheckbox = cardWidth >= 72.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (HourColumnGapDp / 2f).dp),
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
                    contentDescription = hourChipDescription(task, date, includeTime = false),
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
