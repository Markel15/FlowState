package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.kizitonwose.calendar.compose.CalendarState
import com.kizitonwose.calendar.compose.weekcalendar.WeekCalendarState
import com.kizitonwose.calendar.core.CalendarMonth
import com.kizitonwose.calendar.core.Week

/**
 * Observation of the calendars' settled scroll positions
 */

/**
 * The month currently displayed by the grid, updated after each horizontal
 * scroll settles. The `isScrollInProgress to firstVisibleMonth` pair is used
 * so instant (non-animated) scrolls — which never flip `isScrollInProgress`
 * — are still picked up via the `firstVisibleMonth` change.
 */
@Composable
internal fun rememberFirstVisibleMonthAfterScroll(state: CalendarState): CalendarMonth {
    val visibleMonth = remember { mutableStateOf(state.firstVisibleMonth) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to state.firstVisibleMonth }
            .collect { (scrolling, firstVisible) ->
                if (!scrolling) visibleMonth.value = firstVisible
            }
    }
    return visibleMonth.value
}

@Composable
internal fun rememberFirstVisibleWeekAfterScroll(state: WeekCalendarState): Week {
    val visibleWeek = remember { mutableStateOf(state.firstVisibleWeek) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to state.firstVisibleWeek }
            .collect { (scrolling, firstVisible) ->
                if (!scrolling) visibleWeek.value = firstVisible
            }
    }
    return visibleWeek.value
}
