package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.WeekCalendar
import com.kizitonwose.calendar.core.atStartOfMonth
import com.markel.flowstate.core.domain.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * Month ⇄ week calendar that behaves as ONE element during the transition
 *
 * The architecture is a clipping WINDOW over fixed-height content:
 *  - The window Box height animates between the full grid height and one row.
 *  - The month grid ALWAYS measures at its full natural height
 *    (`wrapContentHeight(unbounded = true)`), so it can never compress; it
 *    only slides up (`offset`) so the anchor week's row is pinned to the top
 *    edge while the window closes around it — rows above slide out of view
 *    and rows below slide in behind the pinned one.
 *  - Only at full collapse does the WeekCalendar take over, rendered on the
 *    exact pixels the grid's anchor row occupied  — the swap is imperceptible.
 *
 * The window height during a transition is computed from the SELECTED month's
 * row count (deterministic, race-free) and frozen for the whole gesture.
 *
 * Gestures live in two places: direct vertical drags on the calendar (below)
 * and the task list's nested scroll connection in
 * [com.markel.flowstate.feature.calendar.components.CalendarContent]. Both
 * funnel into [CollapsibleCalendarState.dragBy], which returns the pixels it
 * actually applied.
 */
@Composable
fun CollapsibleCalendar(
    state: CollapsibleCalendarState,
    tasksByDate: Map<LocalDate, List<Task>>,
    selectedDate: LocalDate,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    onDateSelected: (LocalDate) -> Unit,
    monthDayMemory: Map<YearMonth, LocalDate> = emptyMap(),
    weekDayMemory: Map<LocalDate, LocalDate> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { CalendarDayCellHeight.toPx() }

    val progress = state.progress.value
    val rows = weeksInMonth(YearMonth.from(selectedDate), firstDayOfWeek)

    // Grid row (0-based) holding the selected date — the anchor row that gets
    // pinned to the top of the window while folding.
    val anchorRow = remember(selectedDate, firstDayOfWeek) {
        val weekAlignedMonthStart = YearMonth.from(selectedDate).atStartOfMonth()
            .with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        val weekAlignedSelected = selectedDate
            .with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        ChronoUnit.WEEKS.between(weekAlignedMonthStart, weekAlignedSelected)
            .toInt()
            .coerceIn(0, rows - 1)
    }

    val geometry = remember(rowPx, rows, anchorRow) {
        FoldGeometry(rowPx, rows, anchorRow)
    }
    SideEffect { state.geometry = geometry }

    // Window height follows the fold geometry exactly
    val windowHeight: Dp = with(density) { geometry.heightAt(progress).toDp() }

    // Keep the visible calendar in sync when the selection changes externally
    // (out-date taps, Today button, month picker, collapsed week paging…).
    LaunchedEffect(selectedDate) {
        state.scrollToSelected(selectedDate)
    }

    // Fluid behavior (page = selection context, both modes). Paging selects,
    // in precedence order: 1) the day the user last picked INSIDE that page
    // this session (monthDayMemory / weekDayMemory), 2) TODAY when the page
    // is the current one, 3) the page's first day.
    val settledWeek = rememberFirstVisibleWeekAfterScroll(state.weekState)
    LaunchedEffect(settledWeek) {
        if (state.progress.value < 0.99f) return@LaunchedEffect
        val visibleWeekStart = settledWeek.days.first().date
        val selectedWeekStart = selectedDate
            .with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        if (visibleWeekStart == selectedWeekStart) return@LaunchedEffect
        val target = weekDayMemory[visibleWeekStart]
            ?: visibleWeekStart
                .takeIf { !today.isBefore(it) && !today.isAfter(it.plusDays(6)) }
                ?.let { today }
            ?: visibleWeekStart
        onDateSelected(target)
    }
    val settledMonth = rememberFirstVisibleMonthAfterScroll(state.monthState)
    LaunchedEffect(settledMonth) {
        if (state.progress.value > 0.001f) return@LaunchedEffect
        val pagedMonth = settledMonth.yearMonth
        if (pagedMonth == YearMonth.from(selectedDate)) return@LaunchedEffect
        val target = monthDayMemory[pagedMonth]
            ?: if (pagedMonth == YearMonth.from(today)) today else pagedMonth.atDay(1)
        onDateSelected(target)
    }

    // Both calendars are ALWAYS composed
    val weekRender = progress >= 1f && !state.isDragging

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(windowHeight)
            .clipToBounds()
            .draggable(
                state = rememberDraggableState { delta -> state.dragBy(delta) },
                orientation = Orientation.Vertical,
                onDragStarted = { state.onDragStarted(selectedDate) },
                onDragStopped = { velocity -> state.onDragStopped(velocity, selectedDate) },
            ),
    ) {
        HorizontalCalendar(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (weekRender) 0f else 1f)
                .graphicsLayer { alpha = if (weekRender) 0f else 1f }
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset {
                    // Slide the grid so the anchor row is pinned to the
                    // window's top edge while the window closes; rows
                    // above slide out of view, rows below slide in behind
                    // the pinned one. Read per-placement frame.
                    IntOffset(0, -geometry.shiftAt(state.progress.value).roundToInt())
                },
            state = state.monthState,
            dayContent = { day ->
                DayCell(
                    day = day,
                    isSelected = selectedDate == day.date,
                    hasTasks = tasksByDate[day.date]?.isNotEmpty() == true,
                    isToday = day.date == today,
                    onClick = { onDateSelected(day.date) },
                )
            }
        )
        WeekCalendar(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (weekRender) 1f else 0f)
                .graphicsLayer { alpha = if (weekRender) 1f else 0f },
            state = state.weekState,
            dayContent = { day ->
                val pageMonth = YearMonth.from(selectedDate)
                WeekDayCell(
                    day = day,
                    isSelected = selectedDate == day.date,
                    isInPageMonth = YearMonth.from(day.date) == pageMonth,
                    hasTasks = tasksByDate[day.date]?.isNotEmpty() == true,
                    isToday = day.date == today,
                    onClick = { onDateSelected(day.date) },
                )
            }
        )
    }
}
