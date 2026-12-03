package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizitonwose.calendar.core.WeekDay

/**
 * Week row cell. It deliberately mirrors [DayCell]'s styling rules (page
 * month gating for selection, today emphasis, task dots and dimming) so that
 * the week row is pixel-identical to the month grid's row with the same
 * dates — that's what makes the collapse swap imperceptible.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeekDayCell(
    day: WeekDay,
    isSelected: Boolean,
    // Whether the day belongs to the page month (the selected date's month).
    // Equivalent to DayCell's `position == DayPosition.MonthDate`.
    isInPageMonth: Boolean,
    hasTasks: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val shape = MaterialShapes.Pill.toShape()

    val showSelection = isSelected && isInPageMonth
    val isTodayEmphasis = isToday && isInPageMonth
    val showDot = hasTasks && isInPageMonth

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(CalendarDayCellHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(shape)
                .background(
                    color = when {
                        showSelection -> MaterialTheme.colorScheme.primary
                        isTodayEmphasis -> MaterialTheme.colorScheme.surfaceVariant
                        else -> Color.Transparent
                    },
                    shape = shape
                )
                .clickable(onClick = onClick)
        ) {

            Text(
                modifier = Modifier.align(Alignment.Center),
                text = day.date.dayOfMonth.toString(),
                fontSize = 16.sp,
                color = when {
                    showSelection -> MaterialTheme.colorScheme.onPrimary
                    isTodayEmphasis -> MaterialTheme.colorScheme.onSurfaceVariant
                    isInPageMonth -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                },
                fontWeight = if (showSelection || isTodayEmphasis) FontWeight.Bold else FontWeight.Normal
            )

            // Dot if there are tasks
            if (showDot) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .size(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            if (showSelection)
                                MaterialTheme.colorScheme.onPrimary
                            else
                                MaterialTheme.colorScheme.primary
                        )
                )
            }
        }
    }
}
