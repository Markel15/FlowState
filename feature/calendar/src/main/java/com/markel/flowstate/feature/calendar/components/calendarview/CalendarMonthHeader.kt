package com.markel.flowstate.feature.calendar.components.calendarview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.ui.res.stringResource
import com.markel.flowstate.core.data.CalendarAgendaViewMode
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kizitonwose.calendar.compose.CalendarState
import com.markel.flowstate.core.data.CategoryFilter
import com.kizitonwose.calendar.compose.weekcalendar.WeekCalendarState
import com.markel.flowstate.feature.calendar.R
import java.time.YearMonth
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

@Composable
fun CalendarMonthHeader(
    agendaViewMode: CalendarAgendaViewMode = CalendarAgendaViewMode.LIST,
    onAgendaViewModeChange: (CalendarAgendaViewMode) -> Unit = {},
    isExpanded: Boolean,
    monthState: CalendarState,
    weekState: WeekCalendarState,
    selectedDate: java.time.LocalDate,
    onTodayClick: () -> Unit,
    onDateSelected: (java.time.LocalDate) -> Unit,
    today: java.time.LocalDate = java.time.LocalDate.now(),
    categoriesEnabled: Boolean = false,
    categoryFilter: CategoryFilter = CategoryFilter.All,
    onFilterClick: () -> Unit = {},
    ) {

    var isPickerExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var scrollTriggerMonth by remember { mutableStateOf<YearMonth?>(null) }
    var scrollTriggerStamp by remember { mutableStateOf(0L) }

    val displayMonth = if (isExpanded) {
        monthState.firstVisibleMonth.yearMonth
    } else {
        // In the week view: if the selected day is visible, show that month
        // Else, show the one of the visible week (when scrolling)
        val selectedYearMonth = YearMonth.from(selectedDate)
        val visibleWeekYearMonth = YearMonth.from(weekState.firstVisibleWeek.days.first().date)
        if (weekState.firstVisibleWeek.days.any { it.date == selectedDate }) selectedYearMonth else visibleWeekYearMonth  // Check if is selected in the visible week
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isPickerExpanded = !isPickerExpanded }
                    .padding(4.dp)
            ) {
                val monthTitle = displayMonth.month
                    .getDisplayName(TextStyle.FULL, LocalLocale.current.platformLocale)
                    .replaceFirstChar { it.uppercase() }

                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            style = MaterialTheme.typography.headlineMedium.toSpanStyle().copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.35).sp,
                                fontStyle = FontStyle.Italic,
                                fontSize = 33.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            append(monthTitle)
                        }
                        append("  ")
                        withStyle(
                            style = MaterialTheme.typography.displaySmall.toSpanStyle().copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        ) { append(displayMonth.year.toString()) }
                    },
                    lineHeight = 36.sp
                )
                Icon(
                    imageVector = ImageVector.vectorResource(if (isPickerExpanded) R.drawable.arrow_drop_up_24px else R.drawable.arrow_drop_down_24px),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Bottom)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    val viewLabel = stringResource(when (agendaViewMode) {
                        CalendarAgendaViewMode.LIST -> R.string.calendar_view_list
                        CalendarAgendaViewMode.DAY -> R.string.calendar_view_day
                        CalendarAgendaViewMode.WEEK -> R.string.calendar_view_week
                    })
                    IconButton(onClick = { viewMenuExpanded = true }) {
                        Icon(
                            painter = painterResource(when (agendaViewMode) {
                                CalendarAgendaViewMode.LIST -> R.drawable.view_agenda
                                CalendarAgendaViewMode.DAY -> R.drawable.calendar_view_day
                                CalendarAgendaViewMode.WEEK -> R.drawable.calendar_view_week
                            }),
                            contentDescription = stringResource(R.string.calendar_current_view, viewLabel)
                        )
                    }
                    DropdownMenuPopup(
                        expanded = viewMenuExpanded,
                        onDismissRequest = { viewMenuExpanded = false }
                    ) {
                        val modes = CalendarAgendaViewMode.entries
                        DropdownMenuGroup(
                            shapes = MenuDefaults.groupShapes()
                        ) {
                            modes.forEachIndexed { index, mode ->
                                val isSelected = mode == agendaViewMode
                                val label = stringResource(
                                    when (mode) {
                                        CalendarAgendaViewMode.LIST -> R.string.calendar_view_list
                                        CalendarAgendaViewMode.DAY -> R.string.calendar_view_day
                                        CalendarAgendaViewMode.WEEK -> R.string.calendar_view_week
                                    }
                                )
                                val baseIconRes = when (mode) {
                                    CalendarAgendaViewMode.LIST -> R.drawable.view_agenda
                                    CalendarAgendaViewMode.DAY -> R.drawable.calendar_view_day
                                    CalendarAgendaViewMode.WEEK -> R.drawable.calendar_view_week
                                }
                                val filledIconRes = when (mode) {
                                    CalendarAgendaViewMode.LIST -> R.drawable.view_agenda_filled
                                    CalendarAgendaViewMode.DAY -> R.drawable.calendar_view_day_filled
                                    CalendarAgendaViewMode.WEEK -> R.drawable.calendar_view_week_filled
                                }

                                SelectableDropdownMenuItem(
                                    selected = isSelected,
                                    onClick = {
                                        viewMenuExpanded = false
                                        onAgendaViewModeChange(mode)
                                    },
                                    text = { Text(label) },
                                    shapes = MenuDefaults.itemShape(index, modes.size),
                                    colors = MenuDefaults.selectableItemColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(baseIconRes),
                                            contentDescription = null
                                        )
                                    },
                                    selectedLeadingIcon = {
                                        Icon(
                                            painter = painterResource(filledIconRes),
                                            contentDescription = null
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                Box {
                    IconButton(onClick = { moreMenuExpanded = true }) {
                        BadgedBox(badge = {
                            if (categoriesEnabled && categoryFilter is CategoryFilter.Selected) Badge()
                        }) {
                            Icon(painter = painterResource(R.drawable.more_vert),
                                contentDescription = if (categoriesEnabled && categoryFilter is CategoryFilter.Selected)
                                    stringResource(R.string.calendar_more_filtered, categoryFilter.ids.size)
                                else stringResource(R.string.calendar_more))
                        }
                    }
                    DropdownMenuPopup(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false }
                    ) {
                        DropdownMenuGroup(
                            shapes = MenuDefaults.groupShapes()
                        ) {
                            if (categoriesEnabled) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (categoryFilter) {
                                                is CategoryFilter.Selected -> stringResource(
                                                    R.string.filter_categories_active,
                                                    categoryFilter.ids.size
                                                )
                                                else -> stringResource(R.string.calendar_filter)
                                            }
                                        )
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onFilterClick()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.filter_list),
                                            contentDescription = null
                                        )
                                    }
                                )
                            }

                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_go_today)) },
                                onClick = {
                                    moreMenuExpanded = false
                                    scrollTriggerMonth = YearMonth.from(today)
                                    scrollTriggerStamp = System.currentTimeMillis()
                                    onTodayClick()
                                },
                                leadingIcon = {
                                    TodayIcon(
                                        outlineColor = MaterialTheme.colorScheme.onSurface,
                                        dotColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = isPickerExpanded) {
            MonthPicker(
                currentMonth = displayMonth,
                scrollTrigger = scrollTriggerMonth to scrollTriggerStamp,
                onMonthClick = { targetMonth ->
                    val firstDay = targetMonth.atDay(1)

                    // Select the first day of the month. This triggers the LaunchedEffect in the CalendarContent that animates the scrolling.
                    onDateSelected(firstDay)
                }
            )
        }
    }
}