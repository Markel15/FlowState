package com.markel.flowstate.feature.calendar.components.hourly

import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markel.flowstate.core.domain.Task
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds

/** How long the day ⇄ week morph takes. */
internal const val HourlyMorphMillis = 320

/**
 * The hourly agenda: one day or the seven of a week, and the morph between the
 * two.
 *
 * Two items: the untimed strip and the timeline. The timeline is [HourlyGrid];
 * the strip is [UntimedStrip]. Both take the same `days` and the same
 * `progress`, so the two move together during the transition.
 */
@Composable
fun HourlyAgenda(
    week: List<LocalDate>,
    selectedIndex: Int,
    progress: () -> Float,
    weekLayout: Boolean,
    tasksByDate: Map<LocalDate, List<Task>>,
    listState: LazyListState,
    today: LocalDate,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourlyHourHeight,
    gutterWidth: Dp = HourlyGutterWidth,
) {
    // The week is needed as soon as it is the target and until the morph back
    // ends; resting on the day layout the other six columns are not composed.
    val showWeek by remember(weekLayout, progress) {
        derivedStateOf { weekLayout || progress() > 0f }
    }
    val columns = hourlyColumns(week, selectedIndex, showWeek)

    var untimedExpanded by rememberSaveable(week.firstOrNull()) { mutableStateOf(false) }
    val canExpandUntimed = remember(tasksByDate, columns.days) {
        weekHasUntimedOverflow(tasksByDate, columns.days, CollapsedUntimedLimit)
    }
    val untimedLimit = if (untimedExpanded) Int.MAX_VALUE else CollapsedUntimedLimit
    val packedByDate = remember(tasksByDate, columns.days, untimedLimit) {
        columns.days.associateWith { date ->
            packUntimedColumn(tasksByDate[date].orEmpty(), untimedLimit)
        }
    }
    var nowMinutes by remember { mutableIntStateOf(LocalTime.now().toSecondOfDay() / 60) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L.milliseconds)
            nowMinutes = LocalTime.now().toSecondOfDay() / 60
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 64.dp),
    ) {
        item(key = HourlyUntimedItemKey) {
            UntimedStrip(
                days = columns.days,
                selectedIndex = columns.selectedIndex,
                packedByDate = packedByDate,
                gutterWidth = gutterWidth,
                showChevron = canExpandUntimed,
                expanded = untimedExpanded,
                onToggleExpanded = { untimedExpanded = !untimedExpanded },
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                progress = progress,
                weekLayout = weekLayout,
            )
        }
        item(key = HourlyTimelineItemKey) {
            HourlyGrid(
                days = columns.days,
                tasksByDate = tasksByDate,
                today = today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                selectedIndex = columns.selectedIndex,
                progress = progress,
                weekLayout = weekLayout,
            )
        }
    }
}
