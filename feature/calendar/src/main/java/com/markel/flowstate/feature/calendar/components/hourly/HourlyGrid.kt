package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    progress: () -> Float,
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
        // The gutter is fixed, so this width does not change during the morph.
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val totalWidth = maxWidth
            // Chip style flips once, half way, instead of at each width threshold.
            val pastHalf by remember(progress) { derivedStateOf { progress() > 0.5f } }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    days.forEachIndexed { index, date ->
                        val asWeek = dayCount > 1 && (index != selectedIndex || pastHalf)
                        // Chip space once this column is at rest.
                        val restingSlot = chipSlotInsets(if (asWeek) 1f else 0f).slotWidthDp(
                            (if (asWeek) totalWidth / dayCount else totalWidth).value,
                        ).dp
                        key(date) {
                            HourlyDayColumn(
                                date = date,
                                tasks = tasksByDate[date].orEmpty(),
                                placements = placementsByDate[date].orEmpty(),
                                dayIndex = index,
                                dayCount = dayCount,
                                hourHeight = hourHeight,
                                chipHeight = chipHeight,
                                restingSlot = restingSlot,
                                restingGap = chipGapDp(if (asWeek) 1f else 0f).dp,
                                showNowLine = date == today,
                                nowMinutes = nowMinutes,
                                progress = progress,
                                onTaskToggle = onTaskToggle,
                                onTaskClick = onTaskClick,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val edges = columnEdges(constraints.maxWidth, selectedIndex, measurables.size, progress())
                val placeables = measurables.mapIndexed { index, measurable ->
                    measurable.measure(
                        Constraints.fixed(edges[index + 1] - edges[index], constraints.maxHeight),
                    )
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeables.forEachIndexed { index, placeable ->
                        placeable.placeRelative(edges[index], 0)
                    }
                }
            }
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
 *
 * Cards and now line are drawn, and chips are positioned while measuring, so
 * [progress] never recomposes this column.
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
    restingSlot: Dp,
    restingGap: Dp,
    showNowLine: Boolean,
    nowMinutes: Int,
    progress: () -> Float,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val markerColor = MaterialTheme.colorScheme.onSurface
    val cardPath = remember { Path() }
    val timed = tasks.filter { it.id in placements }

    Layout(
        modifier = modifier.drawWithContent {
            val p = progress()
            val insets = hourCellInsets(p)
            val left = insets.startDp.dp.toPx()
            val right = size.width - insets.endDp.dp.toPx()
            val vertical = insets.verticalDp.dp.toPx()
            val hourPx = hourHeight.roundToPx()
            val rtl = layoutDirection == LayoutDirection.Rtl

            if (right > left) {
                repeat(GridHourCount) { hour ->
                    val c = hourCellCorners(dayIndex, dayCount, hour, p)
                    fun radius(dp: Float) = CornerRadius(dp.dp.toPx())
                    cardPath.rewind()
                    cardPath.addRoundRect(
                        RoundRect(
                            left = left,
                            top = hour * hourPx + vertical,
                            right = right,
                            bottom = (hour + 1) * hourPx - vertical,
                            topLeftCornerRadius = radius(if (rtl) c.topEndDp else c.topStartDp),
                            topRightCornerRadius = radius(if (rtl) c.topStartDp else c.topEndDp),
                            bottomRightCornerRadius = radius(if (rtl) c.bottomStartDp else c.bottomEndDp),
                            bottomLeftCornerRadius = radius(if (rtl) c.bottomEndDp else c.bottomStartDp),
                        ),
                    )
                    drawPath(cardPath, cardColor)
                }
            }

            drawContent()

            // Above the chips.
            if (showNowLine && right > left) {
                val top = (hourHeight * (nowMinutes / 60f)).toPx()
                val lineHeight = HourlyNowLineHeight.toPx()
                drawRect(
                    color = markerColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, lineHeight),
                )
                drawCircle(
                    color = markerColor,
                    radius = HourlyNowDotSize.toPx() / 2f,
                    center = Offset(if (rtl) right else left, top + lineHeight / 2f),
                )
            }
        },
        content = {
            // Chips stay inside the column, which can be narrower than them  while the morph runs.
            Layout(
                modifier = Modifier.clipToBounds(),
                content = {
                    timed.forEach { task ->
                        val placement = placements.getValue(task.id)
                        val columns = placement.columnCount.coerceAtLeast(1)
                        val subWidth = (restingSlot - restingGap * (columns - 1)) / columns
                        key(task.id) {
                            HourChip(
                                task = task,
                                showTime = subWidth >= 140.dp,
                                showCheckbox = columns <= 2 && subWidth >= 72.dp,
                                compact = subWidth < 96.dp,
                                textOverflow = TextOverflow.Clip,
                                contentDescription = hourChipDescription(task, date, includeTime = true),
                                onToggle = { onTaskToggle(task) },
                                onClick = { onTaskClick(task.id) },
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val p = progress()
                val slot = chipSlotInsets(p)
                val slotStart = slot.startDp.dp.toPx()
                val slotWidth = slot.slotWidthDp(constraints.maxWidth.toDp().value).dp.toPx()
                val gap = chipGapDp(p).dp.toPx()
                val vertical = hourCellInsets(p).verticalDp.dp.roundToPx()

                val chips = measurables.mapIndexed { index, measurable ->
                    val placement = placements.getValue(timed[index].id)
                    val columns = placement.columnCount.coerceAtLeast(1)
                    val subWidth = ((slotWidth - gap * (columns - 1)) / columns)
                        .coerceAtLeast(1.dp.toPx())
                    val x = (slotStart + (subWidth + gap) * placement.column).roundToInt()
                    val y = (hourHeight * (placement.startMinutes / 60f)).roundToPx() + vertical
                    val placeable = measurable.measure(
                        Constraints.fixed(subWidth.roundToInt(), chipHeight.roundToPx()),
                    )
                    Triple(placeable, x, y)
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    chips.forEach { (placeable, x, y) -> placeable.placeRelative(x, y) }
                }
            }
        },
    ) { measurables, constraints ->
        val chips = measurables.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) { chips.place(0, 0) }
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
