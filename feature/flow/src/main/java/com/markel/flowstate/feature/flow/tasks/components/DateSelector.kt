package com.markel.flowstate.feature.flow.tasks.components

import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.markel.flowstate.feature.flow.tasks.util.HandleSystemBars
import com.markel.flowstate.feature.tasks.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
    val textButtonColors = ButtonDefaults.textButtonColors(contentColor = mainColor)

    // ── Step 1: Date picker dialog ────────
    if (showDatePicker) {
        val initialMillis = dueDate ?: LocalDate.now().atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            initialDisplayMode = if (isLandscape) DisplayMode.Input else DisplayMode.Picker
        )

        Dialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            HandleSystemBars(isLandscape)
            Surface(
                shape = DatePickerDefaults.shape,
                color = datePickerColors.containerColor,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(min = 280.dp, max = 360.dp),
            ) {
                Column {
                    // ── Calendar ────────────────────────────────────────────
                    DatePicker(state = datePickerState, colors = datePickerColors)

                    // ── Options strip (below calendar) ──────────────────────
                    if (onDueTimeChange != null) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        val stripTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clickable { showTimePicker = true }
                                .padding(start = 24.dp, end = if (draftTime != null) 8.dp else 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.schedule_24px),
                                contentDescription = null,
                                tint = stripTint,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = draftTime?.let { formatDueTime(it) }
                                    ?: stringResource(R.string.task_set_time),
                                color = stripTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (draftTime != null) {
                                IconButton(
                                    onClick = {
                                        draftTime = null
                                        onDueTimeChange.invoke(null)
                                    }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.close_24px),
                                        contentDescription = stringResource(R.string.clear_cal),
                                        tint = stripTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    // ── Action buttons ──────────────────────────────────────
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dueDate != null) {
                            TextButton(
                                onClick = {
                                    showDatePicker = false
                                    onDueDateChange(null)
                                },
                                colors = textButtonColors
                            ) { Text(stringResource(R.string.clear_cal)) }
                        }

                        TextButton(
                            onClick = { showDatePicker = false },
                            colors = textButtonColors
                        ) { Text(stringResource(R.string.cancel)) }

                        TextButton(
                            onClick = {
                                showDatePicker = false
                                val selectedDate = datePickerState.selectedDateMillis
                                onDueDateChange(selectedDate)
                                onDueTimeChange?.invoke(if (selectedDate == null) null else draftTime)
                            },
                            colors = textButtonColors
                        ) { Text(stringResource(R.string.ok)) }
                    }
                }
            }
        }
    }

    // ── Step 2: Time picker ────────────────────
    if (showTimePicker && onDueTimeChange != null) {
        // Pre-fill with draft time or a default (09:00)
        val existingMinutes = draftTime ?: 540 // 09:00
        val is24Hour = DateFormat.is24HourFormat(LocalContext.current)

        val timePickerState = rememberTimePickerState(
            initialHour = existingMinutes / 60,
            initialMinute = existingMinutes % 60,
            is24Hour = is24Hour
        )

        var isPickerMode by rememberSaveable { mutableStateOf(true) }
        val displayMode =
            if (isPickerMode) TimePickerDisplayMode.Picker
            else TimePickerDisplayMode.Input

        val onTimeMainColor = MaterialTheme.colorScheme.onPrimary

        val timePickerColors = TimePickerDefaults.colors(
            clockDialColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f),
            selectorColor = mainColor,
            clockDialSelectedContentColor = onTimeMainColor,
            timeSelectorSelectedContainerColor = mainColor,
            timeSelectorSelectedContentColor = onTimeMainColor,
            periodSelectorSelectedContainerColor = mainColor,
            periodSelectorSelectedContentColor = onTimeMainColor,
            periodSelectorBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        )

        val hourMinuteFieldColors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = mainColor,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedTextColor = onTimeMainColor,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedBorderColor = mainColor,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            cursorColor = onTimeMainColor
        )

        val timeInputColors = TimeInputDefaults.colors(
            periodSelectorBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            periodSelectorSelectedContainerColor = mainColor,
            periodSelectorSelectedContentColor = onTimeMainColor,
            periodSelectorContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            timeTextFieldColors = hourMinuteFieldColors
        )

        TimePickerDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.task_time_title)) },
            modeToggleButton = {
                TimePickerDialogDefaults.DisplayModeToggle(
                    displayMode = displayMode,
                    onDisplayModeChange = { isPickerMode = !isPickerMode }
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { showTimePicker = false },
                        colors = textButtonColors
                    ) { Text(stringResource(R.string.cancel)) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        draftTime = timePickerState.hour * 60 + timePickerState.minute
                        showTimePicker = false
                    },
                    colors = textButtonColors
                ) { Text(stringResource(R.string.ok)) }
            }
        ) {
            when (displayMode) {
                TimePickerDisplayMode.Input ->
                    TimeInput(state = timePickerState, colors = timeInputColors)
                else ->
                    TimePicker(state = timePickerState, colors = timePickerColors)
            }
        }
    }

    // ── Trigger UI ────────────────────────────────────────────────────────────
    when {
        dueDate != null && showLabel -> {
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
