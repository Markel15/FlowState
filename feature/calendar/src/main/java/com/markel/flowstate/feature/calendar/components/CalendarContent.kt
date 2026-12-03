package com.markel.flowstate.feature.calendar.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.components.calendarview.CalendarMonthHeader
import com.markel.flowstate.feature.calendar.components.calendarview.CalendarWeekdaysHeader
import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.CollapsibleCalendar
import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.rememberCollapsibleCalendarState
import com.markel.flowstate.feature.calendar.components.taskslist.DailyTasksSection
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun CalendarContent(
    tasksByDate: Map<LocalDate, List<Task>>,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onTaskToggle: (Task) -> Unit,
    // Hoisted from CalendarScreen so that the screen can derive
    // FAB visibility from the same LazyListState that drives this list.
    listState: LazyListState,
    today: LocalDate = LocalDate.now(),
) {
    val currentMonth = remember { YearMonth.from(today) }
    val startMonth = remember { currentMonth.minusMonths(100) }
    val endMonth = remember { currentMonth.plusMonths(100) }
    val firstDayOfWeek = remember { firstDayOfWeekFromLocale() }

    val calendarState = rememberCollapsibleCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = currentMonth,
        firstDayOfWeek = firstDayOfWeek,
        firstVisibleWeekDate = selectedDate
    )

    /*
     * List-anchored folding/unfolding.
     * Conditions are keyed on the exact progress bounds, so a resting
     * intermediate state is always corrected by the next gesture.
     */
    val nestedScrollConnection = remember(calendarState, selectedDate) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                return if (delta < 0f && calendarState.progress.value > 0.001f) {
                    // Fold first (pre-positioning the hidden calendars once
                    // per fold cycle), hand any remainder to the list.
                    calendarState.ensureFoldPrepared(selectedDate)
                    Offset(0f, calendarState.dragBy(delta))
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val delta = available.y
                return if (delta > 0f) {
                    // The list couldn't scroll down further (it is at its top)
                    Offset(0f, calendarState.dragBy(delta))
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val progress = calendarState.progress.value
                return when {
                    // Mid-transition: velocity decides the snap target; keep
                    // the fling away from the list while it settles.
                    calendarState.isMidTransition -> {
                        calendarState.settleAsync(available.y, selectedDate)
                        available
                    }
                    // A flick while the calendar isn't collapsed yet folds it
                    // with momentum instead of scrolling the list.
                    available.y < 0f && progress < 0.999f -> {
                        calendarState.ensureFoldPrepared(selectedDate)
                        calendarState.settleAsync(available.y, selectedDate)
                        available
                    }
                    // A flick down at the list's top unfolds with momentum.
                    available.y > 0f && progress > 0.001f &&
                            !listState.canScrollBackward -> {
                        calendarState.settleAsync(available.y, selectedDate)
                        available
                    }
                    else -> Velocity.Zero
                }
            }
        }
    }

    /*
     * Watchdog: the fold must NEVER rest at an intermediate position. Once no
     * gesture and no animation is in flight for a short grace period, snap to
     * the closest resting position.
     *
     * The grace period + re-check avoids interrupting a slow drag that is
     * driving the fold from the task list.
     */
    val currentSelectedDate by rememberUpdatedState(selectedDate)
    LaunchedEffect(calendarState, listState) {
        snapshotFlow {
            Triple(
                calendarState.isSettling,
                calendarState.isDragging,
                listState.isScrollInProgress,
            )
        }.collect { (settling, dragging, listScrolling) ->
            if (!settling && !dragging && !listScrolling) {
                val progress = calendarState.progress.value
                if (progress > 0.001f && progress < 0.999f) {
                    delay(150.milliseconds)
                    if (!calendarState.isSettling &&
                        !calendarState.isDragging &&
                        !listState.isScrollInProgress
                    ) {
                        val restingProgress = calendarState.progress.value
                        if (restingProgress > 0.001f && restingProgress < 0.999f) {
                            calendarState.settleAsync(0f, currentSelectedDate)
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(nestedScrollConnection)
    ) {
        // MONTH HEADER
        CalendarMonthHeader(
            isExpanded = calendarState.isExpanded,
            monthState = calendarState.monthState,
            weekState = calendarState.weekState,
            selectedDate = selectedDate,
            today = today,
            onTodayClick = {
                onDateSelected(today)
                // The selection may already be today, so the state change alone
                // wouldn't trigger a scroll — request it explicitly.
                calendarState.scrollToSelected(today)
            },
            onDateSelected = { date ->
                onDateSelected(date)
                // Picking an already-selected month must still scroll back to
                // it (e.g. after swiping the grid somewhere else).
                calendarState.scrollToSelected(date)
            }
        )

        // WEEKDAYS
        CalendarWeekdaysHeader()

        // CALENDAR — month ⇄ week as one continuous element
        CollapsibleCalendar(
            state = calendarState,
            tasksByDate = tasksByDate,
            selectedDate = selectedDate,
            today = today,
            firstDayOfWeek = firstDayOfWeek,
            onDateSelected = onDateSelected
        )

        // TASKS LIST
        DailyTasksSection(
            startDate = selectedDate,
            tasksByDate = tasksByDate,
            listState = listState,
            today = today,
            onTaskToggle = onTaskToggle
        )
    }
}
