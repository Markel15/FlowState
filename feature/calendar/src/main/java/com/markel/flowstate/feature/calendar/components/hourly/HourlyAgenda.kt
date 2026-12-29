package com.markel.flowstate.feature.calendar.components.hourly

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

/**
 * The hourly agenda: one day or the seven of a week.
 *
 * Two items: the untimed strip and the timeline. The timeline is [HourlyGrid];
 * the strip is [UntimedStrip]. Both take the same `days` and the same
 * `progress`, so the two move together during the transition.
 */
@Composable
fun HourlyAgenda(
    days: List<LocalDate>,
    tasksByDate: Map<LocalDate, List<Task>>,
    listState: LazyListState,
    today: LocalDate,
    onTaskToggle: (Task) -> Unit,
    onTaskClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourlyHourHeight,
    gutterWidth: Dp = HourlyGutterWidth,
    progress: Float = if (days.size == 1) 0f else 1f,
) {
    var untimedExpanded by rememberSaveable(days.firstOrNull()) { mutableStateOf(false) }
    val canExpandUntimed = remember(tasksByDate, days) {
        weekHasUntimedOverflow(tasksByDate, days, CollapsedUntimedLimit)
    }
    val untimedLimit = if (untimedExpanded) Int.MAX_VALUE else CollapsedUntimedLimit
    val packedByDate = remember(tasksByDate, days, untimedLimit) {
        days.associateWith { date -> packUntimedColumn(tasksByDate[date].orEmpty(), untimedLimit) }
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
                days = days,
                packedByDate = packedByDate,
                gutterWidth = gutterWidth,
                showChevron = canExpandUntimed,
                expanded = untimedExpanded,
                onToggleExpanded = { untimedExpanded = !untimedExpanded },
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                progress = progress,
            )
        }
        item(key = HourlyTimelineItemKey) {
            HourlyGrid(
                days = days,
                tasksByDate = tasksByDate,
                today = today,
                nowMinutes = nowMinutes,
                onTaskToggle = onTaskToggle,
                onTaskClick = onTaskClick,
                hourHeight = hourHeight,
                gutterWidth = gutterWidth,
                progress = progress,
            )
        }
    }
}
