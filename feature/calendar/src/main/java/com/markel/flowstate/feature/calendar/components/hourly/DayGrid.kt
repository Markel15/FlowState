package com.markel.flowstate.feature.calendar.components.hourly

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.designsystem.theme.priority
import com.markel.flowstate.core.domain.Priority
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Day view content.
 *
 * Mounted INSIDE the shared scaffold of [com.markel.flowstate.feature.calendar.components.CalendarContent]:
 * same header, same CollapsibleCalendar, and same `listState` as the agenda.
 * When toggling List ↔ Day, only this body is replaced, so the shared
 * part is not unmounted (no flickering) and scroll-driven collapsing
 * behaves identically to the agenda.
 */
@Composable
fun DayGrid(
    tasks: List<Task>,
    listState: LazyListState,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = 60.dp,
    gutterWidth: Dp = 56.dp,
) {
    val untimed = tasks.filter { it.dueTimeMinutes == null }
    val timedByHour = tasks
        .filter { it.dueTimeMinutes != null }
        .groupBy { it.dueTimeMinutes!! / 60 }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
    ) {
        if (untimed.isNotEmpty()) {
            item(key = "without-hour") {
                NoHourSection(
                    tasks = untimed,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                )
            }
        }
        items(count = 24) { hour ->
            HourRow(
                hour = hour,
                tasks = timedByHour[hour].orEmpty(),
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
            )
        }
    }
}

/**
 * First grid section: Compact chips without description or
 * hour. Tap → editor; checkbox → complete.
 */
@Composable
private fun NoHourSection(
    tasks: List<Task>,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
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
        tasks.forEach { task ->
            HourChip(
                task = task,
                showTime = false,
                onToggle = { onTaskToggle(task) },
                onClick = { onTaskClick(task.id) },
            )
        }
    }
}

/**
 * 1 hour row: Top line, gutter label, and tasks for that hour stacked on the right.
 */
@Composable
private fun HourRow(
    hour: Int,
    tasks: List<Task>,
    hourHeight: Dp,
    gutterWidth: Dp,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = hourHeight),
        ) {
            Box(
                modifier = Modifier
                    .width(gutterWidth)
                    .padding(top = 4.dp, end = 10.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Text(
                    text = hourLabel(hour),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, top = 4.dp, end = 16.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tasks.forEach { task ->
                    HourChip(
                        task = task,
                        showTime = true,
                        onToggle = { onTaskToggle(task) },
                        onClick = { onTaskClick(task.id) },
                    )
                }
            }
        }
    }
}

/**
 * Grid task chip. Full background by priority. The time goes at the END of the chip..
 */
@Composable
private fun HourChip(
    task: Task,
    showTime: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val priorityColor = when (task.priority) {
        Priority.HIGH -> MaterialTheme.priority.highPriority
        Priority.MEDIUM -> MaterialTheme.priority.mediumPriority
        Priority.LOW -> MaterialTheme.priority.lowPriority
        Priority.NOTHING -> null
    }
    val background = priorityColor ?: MaterialTheme.colorScheme.surfaceContainer
    val contentColor = if (priorityColor != null) Color.White
    else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, clip = true)
            .background(background)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ChipCheckbox(
            done = task.isDone,
            priorityColor = priorityColor,
            onToggle = onToggle,
        )
        Text(
            text = task.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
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
