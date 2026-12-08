package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.runtime.Composable
import com.kizitonwose.calendar.core.WeekDay

/**
 * Week-strip day cell: a thin adapter over the shared [CalendarDayCellCore]
 */
@Composable
fun WeekDayCell(
    day: WeekDay,
    isSelected: Boolean,
    isInPageMonth: Boolean,
    hasTasks: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    CalendarDayCellCore(
        date = day.date,
        isSelected = isSelected,
        isInPageMonth = isInPageMonth,
        hasTasks = hasTasks,
        isToday = isToday,
        onClick = onClick,
    )
}
