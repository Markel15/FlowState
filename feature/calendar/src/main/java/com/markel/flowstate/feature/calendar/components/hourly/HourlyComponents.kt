package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.designsystem.theme.priority
import com.markel.flowstate.core.domain.Priority
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Shared with the day and week grids so the time gutter stays aligned. */
internal val HourlyGutterWidth = 56.dp

/** One hour row. Shared so Day and Week scroll to the same time scale. */
internal val HourlyHourHeight = 100.dp

/** Fixed chip height. Tasks have no duration, so the chip must not imply one. */
internal val HourlyChipHeight = 38.dp

internal val HourlyNowLineHeight = 1.5.dp
internal val HourlyNowDotSize = 8.dp

/**
 * How much of its priority color a chip keeps.
 */
internal const val ChipTint = 0.60f

/**
 * How much of its priority color a completed chip keeps.
 */
internal const val DoneChipTint = 0.45f

/** Gutter label: "09:00" in 24h, "9 AM" in 12h. */
@Composable
internal fun hourLabel(hour: Int): String {
    val context = LocalContext.current
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h a"
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(pattern))
}

/**
 * Grid task chip. Full background by priority. The time goes at the END of
 * the chip when [showTime] is true.
 *
 * [compact] tightens padding and type for the narrow week columns. The day
 * grid leaves it off, so its chips stay exactly as they were.
 */
@Composable
internal fun HourChip(
    task: Task,
    showTime: Boolean,
    showCheckbox: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    dense: Boolean = false,
    textOverflow: TextOverflow = TextOverflow.Ellipsis,
    contentDescription: String? = null,
    verticalPadding: Dp? = null,
) {
    val priorityColor = when (task.priority) {
        Priority.HIGH -> MaterialTheme.priority.highPriority
        Priority.MEDIUM -> MaterialTheme.priority.mediumPriority
        Priority.LOW -> MaterialTheme.priority.lowPriority
        Priority.NOTHING -> null
    }
    val done = task.isDone

    val background = when {
        done && priorityColor != null -> priorityColor.copy(alpha = DoneChipTint)
        done -> MaterialTheme.colorScheme.surfaceContainer
        // Keep neutral tasks distinct from the hour card below them.
        priorityColor != null -> priorityColor.copy(alpha = ChipTint)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (done) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val shape = RoundedCornerShape(if (dense) 6.dp else 8.dp)
    val horizontalPadding = if (compact || dense) 4.dp else 8.dp
    val paddingVertical = verticalPadding ?: if (dense) 1.dp else if (compact) 4.dp else 6.dp
    val textStyle = if (compact || dense) {
        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
    } else {
        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = horizontalPadding, vertical = paddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact || dense) 4.dp else 6.dp),
    ) {
        if (showCheckbox) {
            ChipCheckbox(
                done = task.isDone,
                onToggle = onToggle,
            )
        }
        val hideFromAccessibility = if (contentDescription != null) {
            Modifier.clearAndSetSemantics {}
        } else {
            Modifier
        }
        Text(
            text = task.title,
            // A clipped single line looks the same however wide it is measured, so the text is not measured again on every frame.
            modifier = Modifier
                .weight(1f)
                .then(
                    if (textOverflow == TextOverflow.Clip) {
                        Modifier
                            .clipToBounds()
                            .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    } else {
                        Modifier
                    },
                )
                .then(hideFromAccessibility),
            style = textStyle,
            color = contentColor,
            textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
            maxLines = 1,
            softWrap = false,
            overflow = textOverflow,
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
                        modifier = hideFromAccessibility,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
        }
    }
}

/**
 * Compact chip checkbox.
 */
@Composable
private fun ChipCheckbox(
    done: Boolean,
    onToggle: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .border(
                1.2.dp,
                ink.copy(alpha = if (done) 0.9f else 0.45f),
                RoundedCornerShape(5.dp),
            )
            .clickable(onClick = onToggle),
    ) {
        if (done) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.check_24px),
                contentDescription = "Mark as incomplete",
                tint = ink,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}
