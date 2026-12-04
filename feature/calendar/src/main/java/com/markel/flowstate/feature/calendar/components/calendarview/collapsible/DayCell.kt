package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.runtime.Composable
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition

/**
 * Month-grid day cell: a thin adapter over the shared [CalendarDayCellCore]
 */
@Composable
fun DayCell(
    day: CalendarDay,
    isSelected: Boolean,
    hasTasks: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    CalendarDayCellCore(
        date = day.date,
        isSelected = isSelected,
        isInPageMonth = day.position == DayPosition.MonthDate,
        hasTasks = hasTasks,
        isToday = isToday,
        onClick = onClick,
    )
}
