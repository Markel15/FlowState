package com.markel.flowstate.feature.flow.tasks.components

import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalContext
import java.time.LocalTime
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.markel.flowstate.feature.tasks.R
import com.markel.flowstate.feature.flow.tasks.util.HandleSystemBars
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelector(
    dueDate: Long?,
    onDueDateChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    ghostChipWhenUnset: Boolean = false,
    filled: Boolean = false,
    dueTimeMinutes: Int? = null,
    onDueTimeChange: ((Int?) -> Unit)? = null
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var draftTime by remember { mutableStateOf<Int?>(null) }
    fun openDatePicker() { draftTime = dueTimeMinutes; showDatePicker = true }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val mainColor = MaterialTheme.colorScheme.primary
    val datePickerColors = DatePickerDefaults.colors(
        selectedDayContainerColor = mainColor,
        selectedDayContentColor = MaterialTheme.colorScheme.onPrimary,
        todayDateBorderColor = mainColor,
        todayContentColor = mainColor,
        dayContentColor = MaterialTheme.colorScheme.onSurface,
    )
    val textButtonColors = ButtonDefaults.textButtonColors(
        contentColor = mainColor
    )

    if (showDatePicker) {
        val initialMillis = dueDate ?: LocalDate.now().atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            initialDisplayMode = if (isLandscape) DisplayMode.Input else DisplayMode.Picker
        )
        if (!showTimePicker) DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                FlowRow(
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (onDueTimeChange != null) {
                        TextButton(onClick = { showTimePicker = true }, colors = textButtonColors) {
                            val label = if (draftTime == null) stringResource(R.string.task_set_time)
                                else stringResource(R.string.task_change_time, formatDueTime(draftTime!!))
                            Text(label)
                        }
                    }
                    if (dueDate != null) {
                        TextButton(
                            onClick = {
                                showDatePicker = false
                                onDueDateChange(null)
                            },
                            colors = textButtonColors
                        ) {
                            Text(stringResource(R.string.clear_cal))
                        }
                    }

                    TextButton(
                        onClick = { showDatePicker = false },
                        colors = textButtonColors
                    ) {
                        Text(stringResource(R.string.cancel))
                    }

                    TextButton(
                        onClick = {
                            showDatePicker = false
                            val selectedDate = datePickerState.selectedDateMillis
                            onDueDateChange(selectedDate)
                            onDueTimeChange?.invoke(if (selectedDate == null) null else draftTime)
                        },
                        colors = textButtonColors
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        ) {
            HandleSystemBars(isLandscape)
            DatePicker(state = datePickerState, colors = datePickerColors)
        }
        if (showTimePicker) {
            val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
            val timeState = rememberTimePickerState(
                initialHour = (draftTime ?: 540) / 60,
                initialMinute = (draftTime ?: 540) % 60,
                is24Hour = is24Hour
            )
            AlertDialog(
                onDismissRequest = { showTimePicker = false },
                title = { Text(stringResource(R.string.task_time_title)) },
                text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(state = timeState) } },
                confirmButton = {
                    TextButton(onClick = { draftTime = timeState.hour * 60 + timeState.minute; showTimePicker = false }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    Row {
                        if (draftTime != null) TextButton(onClick = { draftTime = null; showTimePicker = false }) {
                            Text(stringResource(R.string.clear_cal))
                        }
                        TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.cancel)) }
                    }
                }
            )
        }
    }

    when {
        dueDate != null && showLabel -> {
            // filled = false → quiet outlined chip
            // filled = true  → solid chip for capture contexts
            val overdue = isDateOverdue(dueDate)
            val containerColor = when {
                overdue -> MaterialTheme.colorScheme.errorContainer
                filled -> MaterialTheme.colorScheme.primary
                else -> Color.Transparent
            }
            val contentColor = when {
                overdue -> MaterialTheme.colorScheme.error
                filled -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.primary
            }
            AssistChip(
                onClick = { openDatePicker() },
                label = {
                    Text(
                        formatDate(dueDate) + (dueTimeMinutes?.takeIf { it in 0..1439 }?.let { " · " + formatDueTime(it) } ?: ""),
                        color = contentColor
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.event_24px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = contentColor
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = containerColor
                ),
                border = if (filled) null else AssistChipDefaults.assistChipBorder(enabled = true),
                modifier = modifier
            )
        }

        ghostChipWhenUnset && showLabel -> {
            GhostMetaChip(
                label = stringResource(R.string.task_meta_add_date),
                iconRes = R.drawable.calendar_today_24px,
                onClick = { openDatePicker() },
                modifier = modifier
            )
        }

        else -> {
            IconButton(
                onClick = { openDatePicker() },
                modifier = modifier
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.calendar_today_24px),
                    "Date",
                    tint = if (dueDate != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun isDateOverdue(timestamp: Long, today: LocalDate = LocalDate.now()): Boolean {
    val date = Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.of("UTC"))
        .toLocalDate()
    return date.isBefore(today)
}
@Composable
fun formatDate(timestamp: Long?, today: LocalDate = LocalDate.now()): String {
    if (timestamp == null) return ""
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.of("UTC")).toLocalDate()

    return when(date) {
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> DateTimeFormatter.ofPattern("d MMM").format(date)
    }
}

@Composable
private fun formatDueTime(minutes: Int): String {
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern(pattern))
}
