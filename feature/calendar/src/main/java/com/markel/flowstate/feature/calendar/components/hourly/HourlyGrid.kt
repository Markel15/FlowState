package com.markel.flowstate.feature.calendar.components.hourly

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The hourly timeline: a gutter with the 24 hour labels plus one column per day.
 *
 * This is the single grid behind the day and the week view. [days] with one
 * element and `progress = 0f` is the day layout; seven elements and
 * `progress = 1f` is the week layout; anything in between is a legal
 * intermediate layout.
 */
@Composable
internal fun HourlyGrid(
    days: List<LocalDate>,
    tasksByDate: Map<LocalDate, List<Task>>,
    today: LocalDate,
    nowMinutes: Int,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourlyHourHeight,
    gutterWidth: Dp = HourlyGutterWidth,
    selectedIndex: Int = 0,
    progress: Float = if (days.size == 1) 0f else 1f,
) {
    val chipHeight = HourlyChipHeight
    val chipDurationMinutes = chipHeight.value / hourHeight.value * 60f
    val placementsByDate = remember(tasksByDate, days, chipDurationMinutes) {
        days.associateWith { date ->
            positionTimedTasks(tasksByDate[date].orEmpty(), chipDurationMinutes)
                .associateBy { it.taskId }
        }
    }
    val dayCount = days.size.coerceAtLeast(1)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(hourHeight * GridHourCount + 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        HourlyGutter(hourHeight = hourHeight, gutterWidth = gutterWidth)
        days.forEachIndexed { index, date ->
            HourlyDayColumn(
                date = date,
                tasks = tasksByDate[date].orEmpty(),
                placements = placementsByDate[date].orEmpty(),
                dayIndex = index,
                dayCount = dayCount,
                hourHeight = hourHeight,
                chipHeight = chipHeight,
                showNowLine = date == today,
                nowMinutes = nowMinutes,
                progress = progress,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                modifier = Modifier
                    // Weights are proportional, so 1/N per column splits evenly
                    // and a 0f column simply disappears.
                    .weight(columnFraction(index, selectedIndex, dayCount, progress).coerceAtLeast(0.0001f))
                    .fillMaxHeight(),
            )
        }
    }
}

/** The 24 hour labels. Always the same width: the columns start after it. */
@Composable
private fun HourlyGutter(
    hourHeight: Dp,
    gutterWidth: Dp,
) {
    Column(modifier = Modifier.width(gutterWidth)) {
        repeat(GridHourCount) { hour ->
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
}

/**
 * One day: hour cards as the background, timed chips in lateral columns when
 * they overlap, and the now line when this day is today.
 */
@Composable
private fun HourlyDayColumn(
    date: LocalDate,
    tasks: List<Task>,
    placements: Map<Int, PositionedTask>,
    dayIndex: Int,
    dayCount: Int,
    hourHeight: Dp,
    chipHeight: Dp,
    showNowLine: Boolean,
    nowMinutes: Int,
    progress: Float,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val insets = hourCellInsets(progress)
        val cardStart = insets.startDp.dp
        val cardEnd = insets.endDp.dp
        val cardVertical = insets.verticalDp.dp
        val cardWidth = insets.cardWidthDp(maxWidth.value).dp
        // Chips do not always fill the card: in the day they stop 19 dp short.
        val slot = chipSlotInsets(progress)
        val slotStart = slot.startDp.dp
        val slotWidth = slot.slotWidthDp(maxWidth.value).dp
        val chipGap = chipGapDp(progress).dp

        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(GridHourCount) { hour ->
                val corners = hourCellCorners(dayIndex, dayCount, hour, progress)
                val shape = RoundedCornerShape(
                    topStart = corners.topStartDp.dp,
                    topEnd = corners.topEndDp.dp,
                    bottomStart = corners.bottomStartDp.dp,
                    bottomEnd = corners.bottomEndDp.dp,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(hourHeight)
                        .padding(
                            start = cardStart,
                            end = cardEnd,
                            top = cardVertical,
                            bottom = cardVertical,
                        )
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }

        if (showNowLine) {
            val markerColor = MaterialTheme.colorScheme.onSurface
            val nowOffset = hourHeight * (nowMinutes / 60f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = cardStart, y = nowOffset)
                    .width(cardWidth)
                    .height(HourlyNowLineHeight)
                    .background(markerColor)
                    .zIndex(4f),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = cardStart - HourlyNowDotSize / 2,
                        y = nowOffset + (HourlyNowLineHeight - HourlyNowDotSize) / 2f,
                    )
                    .size(HourlyNowDotSize)
                    .background(markerColor, CircleShape)
                    .zIndex(5f),
            )
        }

        // Chips stay inside the column: while the morph runs a column can be
        // narrower than the chip's own inset, and an unclipped chip would draw
        // over the gap between columns.
        Box(Modifier.matchParentSize().clipToBounds().zIndex(2f)) {
            tasks.forEach { task ->
                val placement = placements[task.id] ?: return@forEach
                val columns = placement.columnCount.coerceAtLeast(1)
                val subWidth = if (columns == 1) {
                    slotWidth
                } else {
                    ((slotWidth - chipGap * (columns - 1)) / columns).coerceAtLeast(1.dp)
                }
                val chipX = slotStart + (subWidth + chipGap) * placement.column
                HourChip(
                    task = task,
                    showTime = subWidth >= 140.dp,
                    showCheckbox = placement.columnCount <= 2 && subWidth >= 72.dp,
                    compact = subWidth < 96.dp,
                    textOverflow = TextOverflow.Clip,
                    contentDescription = hourChipDescription(task, date, includeTime = true),
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(
                            x = chipX,
                            y = hourHeight * (placement.startMinutes / 60f) + cardVertical,
                        )
                        .width(subWidth.coerceAtLeast(1.dp))
                        .height(chipHeight),
                )
            }
        }
    }
}

/** Title, day, planned time and done state — the time is usually hidden in a narrow column. */
@Composable
internal fun hourChipDescription(task: Task, date: LocalDate, includeTime: Boolean): String {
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
