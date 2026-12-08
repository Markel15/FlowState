package com.markel.flowstate.feature.calendar.components.calendarview.collapsible

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kizitonwose.calendar.compose.CalendarState
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.compose.weekcalendar.WeekCalendarState
import com.kizitonwose.calendar.compose.weekcalendar.rememberWeekCalendarState
import com.kizitonwose.calendar.core.OutDateStyle
import com.kizitonwose.calendar.core.atStartOfMonth
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

// Fling velocities above this (in px/s) force the snap direction of the fold.
internal val FlingThreshold = 500.dp

/**
 * Shared state of the collapsible (month ⇄ week) calendar.
 *
 * The whole transition is driven by a single [progress] value:
 *  - `0f` → fully expanded (month grid)
 *  - `1f` → fully collapsed (single week row)
 *
 * The fold consumes a fixed scroll budget — the height the calendar loses —
 * regardless of which row is selected. Within that budget the grid slides the
 * anchor week's row up to the top: a week in the last row travels several rows
 * over the same gesture a first-row week travels none, so bottom weeks slide
 * proportionally faster and every row lands pinned to the top exactly when
 * the budget is exhausted.
 */
class CollapsibleCalendarState(
    val monthState: CalendarState,
    val weekState: WeekCalendarState,
    private val firstDayOfWeek: DayOfWeek,
    private val scope: CoroutineScope,
    private val density: Density,
    // Saved so the collapsed/expanded choice survives process death.
    private val wasCollapsed: MutableState<Boolean>,
) {
    val progress = Animatable(if (wasCollapsed.value) 1f else 0f)

    /** True while the user is directly dragging the calendar. */
    var isDragging: Boolean by mutableStateOf(false)
        private set

    /** True while a settle (snap-to-edge) animation is in flight. */
    var isSettling: Boolean by mutableStateOf(false)
        private set

    /** True when the calendar is settled (or settling) on the month view. */
    val isExpanded: Boolean get() = progress.targetValue < 0.5f

    /** True while the calendar is between the month and week positions. */
    val isMidTransition: Boolean
        get() = progress.value > 0.001f && progress.value < 0.999f

    /**
     * Pixel geometry of the fold, set by [CollapsibleCalendar] whenever the
     * grid's row count or anchor row changes. null until first layout.
     */
    internal var geometry: FoldGeometry? = null

    // Set when the calendars are pre-positioned for a fold; cleared once the
    // calendar settles fully expanded again.
    private var foldPrepared: Boolean = false

    // Progress mutations run in tracked jobs that cancel each other, so a
    // lingering drag snapshot can never fight a settle animation (or vice
    // versa).
    private var dragJob: Job? = null
    private var settleJob: Job? = null

    // Liveness of the direct drag gesture: refreshed on every drag event, so
    // a stale mark proves the gesture is over even if isDragging got stuck
    // (canceled gesture whose end callback never fired).
    private var lastDragActivity: TimeSource.Monotonic.ValueTimeMark? = null

    private fun markDragActivity() {
        lastDragActivity = TimeSource.Monotonic.markNow()
    }

    /**
     * Called by the idle watchdog right before its idle check: clears a
     * stuck [isDragging] flag when no drag event has arrived recently. A
     * live drag refreshes activity on every pointer event (~every 8–16 ms),
     * so 150 ms of silence proves the gesture is over — even if its end
     * callback was lost. The threshold MUST stay below the watchdog's
     * debounce (250 ms), so a stale flag is provably clearable by the time
     * the check runs.
     */
    fun heartbeat() {
        val last = lastDragActivity
        if (isDragging && (last == null || last.elapsedNow() > 150.milliseconds)) {
            isDragging = false
        }
    }

    private val flingThresholdPx = with(density) { FlingThreshold.toPx() }

    private val settleSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    /**
     * Applies a vertical drag of [deltaPx] (positive = down = unfold) to the
     * fold, tracking the finger 1:1. Returns the height actually applied, so
     * callers can hand any remainder to the task list — when the fold hits an
     * edge the list takes over within the same gesture.
     */
    fun dragBy(deltaPx: Float): Float {
        val geometry = geometry ?: return 0f
        val current = geometry.heightAt(progress.value)
        val applied = (current + deltaPx).coerceIn(geometry.minHeight, geometry.maxHeight) - current
        if (applied != 0f) {
            val next = geometry.progressAt(current + applied)
            markDragActivity()
            // A new drag cancels any running settle animation…
            settleJob?.cancel()
            dragJob?.cancel()
            dragJob = scope.launch {
                // …and this snapshot cancels it too, in case the settle job
                // was mid-scroll when canceled.
                progress.snapTo(next)
                if (next == 0f || next == 1f) wasCollapsed.value = next == 1f
            }
            // Unfolding back to the full month: the next fold must
            // pre-position the calendars again.
            if (next == 0f) foldPrepared = false
        }
        return applied
    }

    /**
     * Instantly pre-positions BOTH calendars for a fold: the week calendar on
     * the selected week and the grid on the selected month. Idempotent and
     * cheap (both scrolls are no-ops when already in place). Must run before
     * the fold reveals the hidden calendar, so the swap happens on
     * pixel-identical content with no flicker.
     */
    fun prepareFold(selectedDate: LocalDate) {
        foldPrepared = true
        scope.launch {
            val targetMonth = YearMonth.from(selectedDate)
            if (monthState.firstVisibleMonth.yearMonth != targetMonth) {
                monthState.scrollToMonth(targetMonth)
            }
            weekState.scrollToWeek(selectedDate)
        }
    }

    /**
     * [prepareFold] once per fold "cycle": called by every gesture entry
     * point (direct drag, list scroll, flick) but only actually pre-positions
     * the calendars on the first call, until the calendar settles expanded
     * again. Keeps per-scroll-event callers cheap.
     */
    fun ensureFoldPrepared(selectedDate: LocalDate) {
        if (!foldPrepared) prepareFold(selectedDate)
    }

    /** Halts any settle animation and marks the gesture as active. */
    fun onDragStarted(selectedDate: LocalDate) {
        markDragActivity()
        isDragging = true
        settleJob?.cancel()
        dragJob?.cancel()
        dragJob = scope.launch {
            // snapTo cancels a running settle animation without moving.
            progress.snapTo(progress.value)
        }
        ensureFoldPrepared(selectedDate)
    }

    /** Marks the gesture as over and snaps to the closest edge or the fling. */
    fun onDragStopped(velocityPx: Float, selectedDate: LocalDate) {
        markDragActivity()
        isDragging = false
        settleAsync(velocityPx, selectedDate)
    }

    /**
     * Snaps to the closest edge, or to the fling direction when the fling is
     * fast enough. The calendar that is about to take over is pre-scrolled
     * (without animation) *before* the height animation, so it is already in
     * place at the pixel-identical swap moment — no crossfade needed. The
     * release velocity feeds the spring so the snap carries the gesture's
     * momentum.
     */
    fun settleAsync(velocityPx: Float, selectedDate: LocalDate) {
        settleJob?.cancel()
        settleJob = scope.launch { settle(velocityPx, selectedDate) }
    }

    suspend fun settle(velocityPx: Float, selectedDate: LocalDate) {
        // Cancel any lingering drag snapshot first
        dragJob?.cancel()
        isSettling = true
        try {
            val geometry = geometry
            val target = when {
                abs(velocityPx) > flingThresholdPx -> if (velocityPx < 0f) 1f else 0f
                else -> if (progress.value >= 0.5f) 1f else 0f
            }
            val targetMonth = YearMonth.from(selectedDate)
            if (target == 1f) {
                // Place the selected week before revealing the week row.
                // Timeout-guarded: a pre-scroll must never be able to stall
                // the settle (the worst case is a stale week on the swap,
                // which the paging-sync effect corrects — never a stuck
                // mid-state).
                withTimeoutOrNull(100.milliseconds) { weekState.scrollToWeek(selectedDate) }
                progress.animateTo(
                    1f,
                    settleSpec,
                    initialVelocity = geometry?.progressVelocity(velocityPx)?.coerceAtLeast(0f) ?: 0f,
                )
            } else {
                // Place the selected month before revealing the grid (instant and
                // invisible while mostly collapsed; a no-op if already there).
                withTimeoutOrNull(100.milliseconds) {
                    if (monthState.firstVisibleMonth.yearMonth != targetMonth) {
                        monthState.scrollToMonth(targetMonth)
                    }
                }
                progress.animateTo(
                    0f,
                    settleSpec,
                    initialVelocity = geometry?.progressVelocity(velocityPx)?.coerceAtMost(0f) ?: 0f,
                )
                // Fully expanded again: the next fold must pre-position again.
                if (progress.value == 0f) foldPrepared = false
            }
            wasCollapsed.value = target == 1f
        } finally {
            isSettling = false
        }
    }

    /**
     * Smoothly scrolls the visible calendar so the selected date's month/week
     * is in view. Used when the selection changes externally (Today button,
     * month picker, out-date taps…).
     *
     * While collapsed, the (hidden) month grid is additionally pre-positioned
     * on the selected month, keeping the grid ready so expanding can swap to
     * it instantly without any visible jump.
     */
    fun scrollToSelected(selectedDate: LocalDate) = scope.launch {
        val targetMonth = YearMonth.from(selectedDate)
        if (progress.targetValue < 0.5f) {
            if (monthState.firstVisibleMonth.yearMonth != targetMonth) {
                monthState.animateScrollToMonth(targetMonth)
            }
        } else {
            val visibleWeekStart = weekState.firstVisibleWeek.days.first().date
                .with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            val targetWeekStart = selectedDate
                .with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            if (targetWeekStart != visibleWeekStart) {
                weekState.animateScrollToWeek(selectedDate)
            }
            if (monthState.firstVisibleMonth.yearMonth != targetMonth) {
                monthState.scrollToMonth(targetMonth)
            }
        }
    }
}

/**
 * Creates and remembers a [CollapsibleCalendarState] plus the two calendar
 * states it coordinates.
 */
@Composable
fun rememberCollapsibleCalendarState(
    startMonth: YearMonth,
    endMonth: YearMonth,
    firstVisibleMonth: YearMonth,
    firstDayOfWeek: DayOfWeek,
    firstVisibleWeekDate: LocalDate,
): CollapsibleCalendarState {
    val wasCollapsed = rememberSaveable { mutableStateOf(false) }
    val monthState = rememberCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = firstVisibleMonth,
        firstDayOfWeek = firstDayOfWeek,
        outDateStyle = OutDateStyle.EndOfGrid,
    )
    val weekState = rememberWeekCalendarState(
        startDate = startMonth.atStartOfMonth(),
        endDate = endMonth.atEndOfMonth(),
        firstVisibleWeekDate = firstVisibleWeekDate,
        firstDayOfWeek = firstDayOfWeek,
    )
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    return remember(monthState, weekState) {
        CollapsibleCalendarState(monthState, weekState, firstDayOfWeek, scope, density, wasCollapsed)
    }
}
