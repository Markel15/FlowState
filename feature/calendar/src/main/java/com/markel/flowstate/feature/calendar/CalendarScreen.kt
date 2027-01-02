package com.markel.flowstate.feature.calendar

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markel.flowstate.core.designsystem.R
import com.markel.flowstate.core.designsystem.components.AnimatedUndoFab
import com.markel.flowstate.core.data.CalendarAgendaViewMode
import com.markel.flowstate.core.designsystem.ui.rememberFabVisibilityState
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.feature.calendar.components.CalendarContent
import com.markel.flowstate.feature.calendar.components.CategoryFilterSheet
import com.markel.flowstate.feature.flow.tasks.TaskViewModel
import com.markel.flowstate.feature.flow.tasks.components.TaskCreationSheetContent
import com.markel.flowstate.feature.flow.tasks.util.HandleSystemBars
import kotlinx.coroutines.delay
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onTaskClick: (Int) -> Unit = {},
    taskViewModel: TaskViewModel = hiltViewModel()
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.addObserver(viewModel)
        onDispose { lifecycleOwner.lifecycle.removeObserver(viewModel) }
    }

    val uiState by viewModel.uiState.collectAsState()
    val draft by taskViewModel.draft.collectAsStateWithLifecycle()
    val agendaViewMode by viewModel.agendaViewMode.collectAsStateWithLifecycle()

    var showUndoButton by remember { mutableStateOf(false) }
    var pendingUndoTask by remember { mutableStateOf<Task?>(null) }
    var showCreationSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    // ── Scroll-aware FAB visibility ────────────────────────
    // Two scroll owners, one per "axis":
    //  - agendaListState: the agenda (LIST). DailyTasksSection owns its own
    //    list and only mirrors its position here, for the FAB.
    //  - hourlyListState: Day + Week share this one instance. Same items, same
    //    hour scale, so the scroll is shared by construction.
    val agendaListState = rememberLazyListState()
    val hourlyListState = rememberLazyListState()
    val activeListState = if (agendaViewMode == CalendarAgendaViewMode.LIST) {
        agendaListState
    } else {
        hourlyListState
    }
    val fabVisible by rememberFabVisibilityState(
        lazyListState = activeListState,
    )

    LaunchedEffect(showUndoButton) {
        if (showUndoButton) {
            delay(3500L)
            showUndoButton = false
            pendingUndoTask = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        modifier = Modifier
            .fillMaxSize(),
        floatingActionButton = {
            MediumFloatingActionButton(
                onClick = {
                    // Use the selected date in the calendar by default when creating a task
                    (uiState as? CalendarUiState.Success)?.selectedDate?.let { date ->
                        val millis = date.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
                        taskViewModel.updateDraftDueDate(millis)
                        taskViewModel.updateDraftDueTime(null)
                    }
                    showCreationSheet = true
                },
                modifier = Modifier.animateFloatingActionButton(
                    visible = fabVisible,
                    alignment = Alignment.BottomEnd,
                )
            ) {
                Icon(
                    ImageVector.vectorResource(R.drawable.add_24px),
                    contentDescription = "Add task",
                    modifier = Modifier.size(FloatingActionButtonDefaults.MediumIconSize),
                )
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                when (val state = uiState) {
                    is CalendarUiState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    is CalendarUiState.Success -> {
                        CalendarContent(
                            agendaViewMode = agendaViewMode,
                            onAgendaViewModeChange = viewModel::setAgendaViewMode,
                            tasksByDate = state.tasksByDate,
                            selectedDate = state.selectedDate,
                            today = state.today,
                            categoriesEnabled = state.categoriesEnabled,
                            categoryFilter = state.categoryFilter,
                            onFilterClick = { showFilterSheet = true },
                            onDateSelected = viewModel::onDateSelected,
                            onTaskClick = onTaskClick,
                            onTaskToggle = { task ->
                                val isTaskDisappearing = task.dueDate == null && task.isDone

                                viewModel.toggleTaskDone(task)

                                if (isTaskDisappearing) {
                                    pendingUndoTask = task
                                    showUndoButton = true

                                }
                            },
                            listState = agendaListState,
                            hourlyListState = hourlyListState,
                        )
                    }
                }
            }

            if (showCreationSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showCreationSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    dragHandle = null,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                ) {
                    val configuration = LocalConfiguration.current
                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    HandleSystemBars(isLandscape)

                    TaskCreationSheetContent(
                        title = draft.title,
                        onTitleChange = { taskViewModel.updateDraftTitle(it) },
                        description = draft.description,
                        onDescriptionChange = { taskViewModel.updateDraftDescription(it) },
                        priority = draft.priority,
                        onPriorityChange = { taskViewModel.updateDraftPriority(it) },
                        dueDate = draft.dueDate,
                        onDueDateChange = { taskViewModel.updateDraftDueDate(it) },
                        dueTimeMinutes = draft.dueTimeMinutes,
                        onDueTimeChange = { taskViewModel.updateDraftDueTime(it) },
                        reminderTime = draft.reminderTime,
                        onReminderTimeChange = { taskViewModel.updateDraftReminderTime(it) },
                        onSave = { _, _, _, _, _ ->
                            taskViewModel.submitDraft()
                            showCreationSheet = false
                        }
                    )
                }
            }

            if (showFilterSheet) {
                val success = uiState as? CalendarUiState.Success
                if (success != null) {
                    CategoryFilterSheet(
                        categories = success.categories,
                        currentFilter = success.categoryFilter,
                        onApply = { filter ->
                            viewModel.applyCategoryFilter(filter)
                            showFilterSheet = false
                        },
                        onDismiss = { showFilterSheet = false },
                    )
                }
            }

            AnimatedUndoFab(
                visible = showUndoButton,
                onUndoClick = {
                    pendingUndoTask?.let { task ->
                        viewModel.undoTaskToggle(task)
                        showUndoButton = false
                        pendingUndoTask = null
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
            )

        }
    }
}