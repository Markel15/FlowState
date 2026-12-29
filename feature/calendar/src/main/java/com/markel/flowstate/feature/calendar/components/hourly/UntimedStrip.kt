package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import java.time.LocalDate

/** Minimum lane height: shorter than a timed chip, the strip must not compete with the timeline. */
internal val UntimedLaneHeight = 26.dp
internal val UntimedLaneGap = 3.dp

/** Chips shown per day before the gutter chevron expands the strip. */
internal const val CollapsedUntimedLimit = 2

/** Above this lane width the strip can afford regular type instead of the dense one. */
private val CompactLaneWidth = 96.dp

/**
 * Untimed tasks as a lane per day, above the grid, for one day or for seven.
 *
 * The lanes follow the grid columns (`columnFraction`) and the chip slot
 * (`chipSlotInsets`), so during the day ⇄ week transition the strip moves with
 * the timeline instead of jumping from one wide lane to seven narrow ones.
 *
 * Two chips per day until the gutter chevron expands the strip.
 */
@Composable
internal fun UntimedStrip(
    days: List<LocalDate>,
    selectedIndex: Int,
    packedByDate: Map<LocalDate, UntimedColumn>,
    gutterWidth: Dp,
    showChevron: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    progress: Float = 1f,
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
    val dayCount = days.size.coerceAtLeast(1)
    val slot = chipSlotInsets(progress)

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
            days.forEachIndexed { index, date ->
                UntimedDayLane(
                    date = date,
                    packed = packedByDate[date] ?: UntimedColumn(emptyList(), 0),
                    slot = slot,
                    onExpand = onToggleExpanded,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                    modifier = Modifier
                        .weight(
                            columnFraction(index, selectedIndex, dayCount, progress)
                                .coerceAtLeast(0.0001f),
                        ),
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
                AnimatedVisibility(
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
private fun UntimedDayLane(
    date: LocalDate,
    packed: UntimedColumn,
    slot: ChipSlotInsets,
    onExpand: () -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val laneWidth = slot.slotWidthDp(maxWidth.value).dp
        val compact = laneWidth < CompactLaneWidth
        val showCheckbox = laneWidth >= 72.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = slot.startDp.dp, end = slot.endDp.dp),
            verticalArrangement = Arrangement.spacedBy(UntimedLaneGap),
        ) {
            packed.visible.forEach { task ->
                HourChip(
                    task = task,
                    showTime = false,
                    showCheckbox = showCheckbox,
                    compact = compact,
                    // A narrow lane is dense or it does not fit; a wide lane can breathe.
                    dense = compact,
                    textOverflow = TextOverflow.Clip,
                    contentDescription = hourChipDescription(task, date, includeTime = false),
                    onToggle = { onTaskToggle(task) },
                    onClick = { onTaskClick(task.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UntimedLaneHeight),
                )
            }
            if (packed.overflowCount > 0) {
                UntimedOverflowLabel(
                    count = packed.overflowCount,
                    compact = compact,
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
    compact: Boolean,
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
        style = if (compact) {
            MaterialTheme.typography.labelSmallEmphasized
        } else {
            MaterialTheme.typography.bodyMediumEmphasized
        },
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}
