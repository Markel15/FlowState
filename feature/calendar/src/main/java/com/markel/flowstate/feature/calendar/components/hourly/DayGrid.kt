package com.markel.flowstate.feature.calendar.components.hourly

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.markel.flowstate.core.designsystem.theme.priority
import com.markel.flowstate.core.domain.Priority
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds

/**
 * Day view content.
 *
 * Mounted INSIDE the shared scaffold of
 * [com.markel.flowstate.feature.calendar.components.CalendarContent]:
 * same header, same CollapsibleCalendar, and same `listState` as the
 * agenda, so switching List ↔ Day only swaps this body (no flickering)
 * and scroll-driven collapsing behaves identically.
 *
 * Final behavior: lateral columns for overlapping tasks
 * ([positionTimedTasks]), checkbox hidden when a cluster has more than
 * two columns, time at the end of the chip (hidden when the chip is
 * narrow).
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
    hourHeight: Dp = 100.dp,
    gutterWidth: Dp = 56.dp,
) {
    val untimed = tasks.filter { it.dueTimeMinutes == null }
    val timed = tasks.filter { it.dueTimeMinutes != null }

    // Chip height is fixed; expressed in minutes it becomes the overlap
    // estimate consumed by the pure layout function.
    val chipHeight = 38.dp
    val chipDurationMinutes = chipHeight.value / hourHeight.value * 60f
    val placements = positionTimedTasks(timed, chipDurationMinutes)
        .associateBy { it.taskId }

    // Clock for the now line + the initial scroll (ticks once a minute).
    var nowMinutes by remember { mutableIntStateOf(LocalTime.now().toSecondOfDay() / 60) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L.milliseconds)
            nowMinutes = LocalTime.now().toSecondOfDay() / 60
        }
    }

    // Collapse state survives date changes
    var untimedExpanded by rememberSaveable { mutableStateOf(false) }

    // Scroll behavior:
    //  - date changes NEVER touch the scroll
    //  - positioning happens only on a fresh entry into this view (app
    //    start or List ↔ Day switch): today → current hour, other days
    //    → first task − 45 min;
    //  - returning from the editor keeps the restored position (this
    //    flag is saved at entry level and stays true on re-entry).
    var scrollPositioned by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    LaunchedEffect(selectedDate) {
        if (scrollPositioned) return@LaunchedEffect
        val target: Dp = if (selectedDate == today) {
            hourHeight * (nowMinutes / 60f) - 60.dp
        } else {
            val firstTask = timed.minOfOrNull { it.dueTimeMinutes!! }
            if (firstTask != null) {
                hourHeight * ((firstTask - 45).coerceAtLeast(0) / 60f) - 40.dp
            } else {
                0.dp
            }
        }.coerceAtLeast(0.dp)
        // Item 0 is the untimed strip when present; the timeline follows.
        val timelineIndex = if (untimed.isEmpty()) 0 else 1
        listState.scrollToItem(timelineIndex, with(density) { target.roundToPx() })
        scrollPositioned = true
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
    ) {
        // Untimed strip: first item of the grid, max 2 visible.
        if (untimed.isNotEmpty()) {
            item(key = "without-hour") {
                NoHourSection(
                    tasks = untimed,
                    expanded = untimedExpanded,
                    onExpandedChange = { untimedExpanded = it },
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                )
            }
        }
        item(key = "day-timeline") {
            DayTimeline(
                timed = timed,
                placements = placements,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                chipHeight = chipHeight,
                showNowLine = selectedDate == today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
            )
        }
    }
}

/**
 * First section of the grid: untimed tasks as compact chips without
 * description or time. Max 2 visible.
 */
@Composable
private fun NoHourSection(
    tasks: List<Task>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    val visible = if (expanded) tasks else tasks.take(2)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.calendar_sin_hora),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        visible.forEach { task ->
            HourChip(
                task = task,
                showTime = false,
                showCheckbox = true,
                onToggle = { onTaskToggle(task) },
                onClick = { onTaskClick(task.id) },
            )
        }
        if (tasks.size > 2) {
            val extra = tasks.size - 2
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onExpandedChange(!expanded) }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!expanded) {
                    Text(
                        text = extra.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = ImageVector.vectorResource(
                        if (expanded) R.drawable.arrow_drop_up_24px
                        else R.drawable.arrow_drop_down_24px
                    ),
                    contentDescription = stringResource(
                        if (expanded) R.string.calendar_sin_hora_less
                        else R.string.calendar_sin_hora_more,
                        extra,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * 00:00–24:00 timeline: hour lines + gutter labels as the background
 * layer, the now line (today only), and the timed chips absolutely
 * positioned by [positionTimedTasks] — overlapping tasks sit side by
 * side in lateral columns.
 */
@Composable
private fun DayTimeline(
    timed: List<Task>,
    placements: Map<Int, PositionedTask>,
    hourHeight: Dp,
    gutterWidth: Dp,
    chipHeight: Dp,
    showNowLine: Boolean,
    nowMinutes: Int,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(hourHeight * 24 + 16.dp),
    ) {
        val contentWidth = maxWidth - gutterWidth

        // Background: individually inset, rounded hour cells. The gutter
        // remains clear so the time labels sit beside the cards.
        Column(modifier = Modifier.fillMaxSize()) {
            repeat(24) { hour ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(hourHeight),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = gutterWidth + 4.dp, y = 3.dp)
                            .width((contentWidth - 8.dp).coerceAtLeast(0.dp))
                            .height((hourHeight - 6.dp).coerceAtLeast(0.dp))
                            .clip(RoundedCornerShape(topStart = 12.dp,
                                bottomStart = 12.dp,
                                topEnd = 0.dp,
                                bottomEnd = 0.dp,))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                    if (hour != 0) {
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
        }

        // Now line — only while viewing today .
        if (showNowLine) {
            val markerColor = MaterialTheme.colorScheme.onSurface
            val nowOffset = hourHeight * (nowMinutes / 60f)
            val lineHeight = 1.5.dp
            val dotSize = 8.dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = gutterWidth + 4.dp,
                        y = nowOffset,
                    )
                    .width((contentWidth - 8.dp).coerceAtLeast(0.dp))
                    .height(lineHeight)
                    .background(markerColor)
                    .zIndex(4f),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = gutterWidth,
                        y = nowOffset + (lineHeight - dotSize) / 2f,
                    )
                    .size(dotSize)
                    .background(markerColor, CircleShape)
                    .zIndex(5f),
            )
        }

        // Timed chips in their lateral columns.
        timed.forEach { task ->
            val placement = placements[task.id] ?: return@forEach
            val columns = placement.columnCount.coerceAtLeast(1)
            val columnWidth = (contentWidth - 20.dp).coerceAtLeast(0.dp) / columns
            HourChip(
                task = task,
                // The time hides on narrow columns so it never steals title space.
                showTime = columnWidth >= 140.dp,
                // More than 2 stacked in the same slot: no checkbox.
                showCheckbox = placement.columnCount <= 2,
                onToggle = { onTaskToggle(task) },
                onClick = { onTaskClick(task.id) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = gutterWidth + 4.dp + columnWidth * placement.column,
                        y = hourHeight * (placement.startMinutes / 60f) + 3.dp,
                    )
                    .width((columnWidth - 3.dp).coerceAtLeast(40.dp))
                    .height(chipHeight)
                    .zIndex(2f),
            )
        }
    }
}

/**
 * Grid task chip. Full background by priority. The time goes at the END of the chip.
 */
@Composable
private fun HourChip(
    task: Task,
    showTime: Boolean,
    showCheckbox: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val priorityColor = when (task.priority) {
        Priority.HIGH -> MaterialTheme.priority.highPriority
        Priority.MEDIUM -> MaterialTheme.priority.mediumPriority
        Priority.LOW -> MaterialTheme.priority.lowPriority
        Priority.NOTHING -> null
    }
    // Keep neutral tasks distinct from the hour card below them.
    val background = priorityColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (priorityColor != null) Color.White
    else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, clip = true)
            .background(background)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showCheckbox) {
            ChipCheckbox(
                done = task.isDone,
                priorityColor = priorityColor,
                onToggle = onToggle,
            )
        }
        Text(
            text = task.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = if (task.isDone) contentColor.copy(alpha = 0.7f) else contentColor,
            textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showTime) {
            task.dueTimeMinutes
                ?.takeIf { it in 0..1439 }
                ?.let { minutes ->
                    val context = LocalContext.current
                    val pattern =
                        if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
                    val time = LocalTime.of(minutes / 60, minutes % 60)
                        .format(DateTimeFormatter.ofPattern(pattern))
                    Text(
                        text = time,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
        }
    }
}

/**
 * Compact chip checkbox
 */
@Composable
private fun ChipCheckbox(
    done: Boolean,
    priorityColor: Color?,
    onToggle: () -> Unit,
) {
    val border = if (priorityColor != null) Color.White.copy(alpha = 0.85f)
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val fill = when {
        done && priorityColor != null -> Color.White
        done -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val glyph = when {
        done && priorityColor != null -> priorityColor
        done -> Color.White
        else -> Color.Transparent
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(fill)
            .border(1.2.dp, if (done && priorityColor == null) MaterialTheme.colorScheme.primary else border, RoundedCornerShape(5.dp))
            .clickable(onClick = onToggle),
    ) {
        if (done) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.check_24px),
                contentDescription = "Mark as incomplete",
                tint = glyph,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

/** Gutter label: "09:00" in 24h, "9 AM" in 12h. */
@Composable
private fun hourLabel(hour: Int): String {
    val context = LocalContext.current
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h a"
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(pattern))
}
