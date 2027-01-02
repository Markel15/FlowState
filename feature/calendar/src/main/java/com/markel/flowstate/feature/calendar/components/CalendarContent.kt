package com.markel.flowstate.feature.calendar.components

import androidx.compose.runtime.withFrameNanos
import com.markel.flowstate.feature.calendar.components.hourly.weekGutter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.markel.flowstate.core.data.CalendarAgendaViewMode
import com.markel.flowstate.core.data.CategoryFilter
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.components.calendarview.CalendarMonthHeader
import com.markel.flowstate.feature.calendar.components.calendarview.CalendarWeekdaysHeader
import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.CollapsibleCalendar
import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.rememberCollapsibleCalendarState
import com.markel.flowstate.feature.calendar.components.hourly.HourlyAgenda
import com.markel.flowstate.feature.calendar.components.hourly.HourlyHourHeight
import com.markel.flowstate.feature.calendar.components.hourly.HourlyMorphMillis
import com.markel.flowstate.feature.calendar.components.hourly.HourlyTimelineItemIndex
import com.markel.flowstate.feature.calendar.components.hourly.initialHourlyAnchorMinutes
import com.markel.flowstate.feature.calendar.components.hourly.weekDates
import com.markel.flowstate.feature.calendar.components.taskslist.DailyTasksSection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun CalendarContent(
    agendaViewMode: CalendarAgendaViewMode = CalendarAgendaViewMode.LIST,
    onAgendaViewModeChange: (CalendarAgendaViewMode) -> Unit = {},
    tasksByDate: Map<LocalDate, List<Task>>,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    // Hoisted from CalendarScreen so that the screen can derive
    // FAB visibility from the same LazyListState that drives this list.
    // Agenda (LIST) position; DailyTasksSection mirrors into it for the FAB.
    listState: LazyListState,
    // Day + Week share this single state: same items, same hour scale.
    hourlyListState: LazyListState,
    today: LocalDate = LocalDate.now(),
    categoriesEnabled: Boolean = false,
    categoryFilter: CategoryFilter = CategoryFilter.All,
    onFilterClick: () -> Unit = {},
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
     * Paging back to a visited page restores that day instead of the page's first day.
     */
    var monthDayMemory by rememberSaveable { mutableStateOf(mapOf<YearMonth, LocalDate>()) }
    var weekDayMemory by rememberSaveable { mutableStateOf(mapOf<LocalDate, LocalDate>()) }

    val handleDateSelected: (LocalDate) -> Unit = { date ->
        monthDayMemory = monthDayMemory + (YearMonth.from(date) to date)
        weekDayMemory = weekDayMemory +
            (date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)) to date)
        onDateSelected(date)
    }

    /*
     * List-anchored folding/unfolding.
     * Conditions are keyed on the exact progress bounds, so a resting
     * intermediate state is always corrected by the next gesture.
     */
    val nestedScrollConnection = remember(calendarState, selectedDate) {
        object : NestedScrollConnection {
            // Decide once per nested-scroll gesture whether it began at the
            // task list's top. This prevents the remainder of a drag that
            // merely reaches the top from also unfolding the calendar.
            private var gestureStartKnown = false
            private var gestureStartedAtListTop = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                // Fold whenever anything remains to fold
                return if (delta < 0f && calendarState.progress.value < 0.999f) {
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
                if (!gestureStartKnown && (delta != 0f || consumed.y != 0f)) {
                    gestureStartKnown = true
                    // A downward drag at the top has no child-consumed
                    // distance. In that case the calendar can be expanded.
                    // If that is not the case Offset zero (no movement) and
                    // wait for the next scroll from the top to expand it.
                    gestureStartedAtListTop = delta > 0f && consumed.y == 0f
                }
                return if (delta > 0f && gestureStartedAtListTop) {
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
                    available.y > 0f && progress > 0.001f && gestureStartKnown && gestureStartedAtListTop -> {
                        calendarState.settleAsync(available.y, selectedDate)
                        available
                    }
                    else -> Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                gestureStartKnown = false
                gestureStartedAtListTop = false
                return Velocity.Zero
            }
        }
    }

    // The morph between the day and the week layout
    val weekLayout = agendaViewMode == CalendarAgendaViewMode.WEEK
    val hourlyProgress = remember { Animatable(if (weekLayout) 1f else 0f) }
    LaunchedEffect(weekLayout) {
        // Let the seven columns compose while nothing moves yet, so that cost
        // does not land in the first frames of the animation.
        withFrameNanos { }
        withFrameNanos { }
        hourlyProgress.animateTo(
            targetValue = if (weekLayout) 1f else 0f,
            animationSpec = tween(durationMillis = HourlyMorphMillis, easing = FastOutSlowInEasing)
        )
    }
    // Handed down as a lambda: the value is only read in layout and draw.
    val morphProgress = remember { { hourlyProgress.value } }

    // The week the hourly agenda draws, and where the selected day sits in it.
    val hourlyWeek = remember(selectedDate, firstDayOfWeek) {
        weekDates(selectedDate, firstDayOfWeek)
    }
    val hourlySelectedIndex = hourlyWeek.indexOf(selectedDate)

    /*
     * Initial placement of the hourly scroll.
     */
    var hourlyAnchorApplied by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val currentTasksByDate by rememberUpdatedState(tasksByDate)
    LaunchedEffect(agendaViewMode) {
        if (agendaViewMode == CalendarAgendaViewMode.LIST) {
            hourlyAnchorApplied = false
            return@LaunchedEffect
        }
        if (hourlyAnchorApplied) return@LaunchedEffect
        val days = if (agendaViewMode == CalendarAgendaViewMode.WEEK) {
            weekDates(selectedDate, firstDayOfWeek)
        } else {
            listOf(selectedDate)
        }
        val minutes = initialHourlyAnchorMinutes(
            days = days,
            today = today,
            nowMinutes = LocalTime.now().toSecondOfDay() / 60,
            tasksByDate = currentTasksByDate,
        )
        hourlyListState.scrollToItem(
            HourlyTimelineItemIndex,
            with(density) { (HourlyHourHeight * (minutes / 60f)).roundToPx() },
        )
        hourlyAnchorApplied = true
    }

    // The list that is actually on screen: the fold watchdog must observe that one
    val activeListState = if (agendaViewMode == CalendarAgendaViewMode.LIST) {
        listState
    } else {
        hourlyListState
    }

    /*
     * Watchdog (event-driven): the fold must NEVER rest at an intermediate
     * position. It observes the PROGRESS itself, not the flags around it: to
     * end up resting mid-way, the progress must change to a mid-value, and
     * that change is an emission this flow cannot miss. The debounce is the
     * grace period: while a drag is live, every frame emits and restarts the
     * pending wait, so the check only runs once the progress has stopped moving.
     */
    val currentSelectedDate by rememberUpdatedState(selectedDate)
    LaunchedEffect(calendarState, activeListState) {
        snapshotFlow { calendarState.progress.value }
            .filter { it > 0.0001f && it < 0.9999f } // only mid-states matter
            .collectLatest {
                delay(250.milliseconds) // debounce: live drags keep restarting this
                calendarState.heartbeat()
                val progress = calendarState.progress.value
                val idle = !calendarState.isSettling &&
                    !calendarState.isDragging &&
                    !activeListState.isScrollInProgress
                if (idle && progress > 0.0001f && progress < 0.9999f) {
                    calendarState.settleAsync(0f, currentSelectedDate)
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
            agendaViewMode = agendaViewMode,
            onAgendaViewModeChange = onAgendaViewModeChange,
            isExpanded = calendarState.isExpanded,
            monthState = calendarState.monthState,
            weekState = calendarState.weekState,
            selectedDate = selectedDate,
            today = today,
            onTodayClick = {
                handleDateSelected(today)
                // The selection may already be today, so the state change alone
                // wouldn't trigger a scroll — request it explicitly.
                calendarState.scrollToSelected(today)
            },
            onDateSelected = { date ->
                handleDateSelected(date)
                // Picking an already-selected month must still scroll back to
                // it (e.g. after swiping the grid somewhere else).
                calendarState.scrollToSelected(date)
            },
            categoriesEnabled = categoriesEnabled,
            categoryFilter = categoryFilter,
            onFilterClick = onFilterClick,
        )

        // WEEKDAYS
        // Week grid columns start after the time gutter; at 0f the calendar is full width.
        CalendarWeekdaysHeader(modifier = Modifier.weekGutter(morphProgress))

        // CALENDAR — month ⇄ week as one continuous element
        CollapsibleCalendar(
            state = calendarState,
            tasksByDate = tasksByDate,
            selectedDate = selectedDate,
            today = today,
            firstDayOfWeek = firstDayOfWeek,
            onDateSelected = handleDateSelected,
            monthDayMemory = monthDayMemory,
            weekDayMemory = weekDayMemory,
            modifier = Modifier.weekGutter(morphProgress),
        )

        /*
         * The agenda and the hourly views are two readings of the same day, so
         * the change between them is a crossfade in place.
         */
        AnimatedContent(
            targetState = agendaViewMode == CalendarAgendaViewMode.LIST,
            transitionSpec = {
                fadeIn(
                    animationSpec = tween(
                        durationMillis = AgendaFadeInMillis,
                        delayMillis = AgendaFadeOutMillis,
                        easing = LinearOutSlowInEasing,
                    ),
                ) togetherWith fadeOut(
                    animationSpec = tween(
                        durationMillis = AgendaFadeOutMillis,
                        easing = FastOutLinearInEasing,
                    ),
                )
            },
            modifier = Modifier.fillMaxSize(),
            label = "agendaMode",
        ) { isAgenda ->
            if (isAgenda) {
                DailyTasksSection(
                    startDate = selectedDate,
                    tasksByDate = tasksByDate,
                    listState = listState,
                    today = today,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick
                )
            } else {
                // Day and week are the same component so switching between them does not swap composables.
                HourlyAgenda(
                    week = hourlyWeek,
                    selectedIndex = hourlySelectedIndex,
                    progress = morphProgress,
                    weekLayout = weekLayout,
                    tasksByDate = tasksByDate,
                    listState = hourlyListState,
                    today = today,
                    onTaskToggle = onTaskToggle,
                    onTaskClick = onTaskClick,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/**
 * The agenda leaves in [AgendaFadeOutMillis] and only then the hourly view
 * arrives: the two are never half visible at once.
 */
private const val AgendaFadeOutMillis = 90
private const val AgendaFadeInMillis = 210
