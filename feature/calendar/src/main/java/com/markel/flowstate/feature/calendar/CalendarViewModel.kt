package com.markel.flowstate.feature.calendar

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markel.flowstate.core.data.CalendarAgendaViewMode
import com.markel.flowstate.core.data.CategoryFilter
import com.markel.flowstate.core.data.UserPreferencesRepository
import com.markel.flowstate.core.domain.Category
import com.markel.flowstate.core.domain.CategoryRepository
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.core.domain.TaskRepository
import com.markel.flowstate.core.domain.usecase.tasks.ToggleTaskUseCase
import com.markel.flowstate.core.notifications.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

// UI state
sealed interface CalendarUiState {
    data object Loading : CalendarUiState
    data class Success(
        val tasksByDate: Map<LocalDate, List<Task>>,
        val selectedDate: LocalDate = LocalDate.now(),
        val today: LocalDate = LocalDate.now(),
        val categories: List<Category> = emptyList(),
        val categoriesEnabled: Boolean = false,
        val categoryFilter: CategoryFilter = CategoryFilter.All,
    ) : CalendarUiState
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val toggleTaskUseCase: ToggleTaskUseCase,
    private val reminderScheduler: ReminderScheduler
) : ViewModel(), DefaultLifecycleObserver {

    private data class DateState(
        val today: LocalDate = LocalDate.now(),
        val selectedDate: LocalDate = today
    )

    private val _dateState = MutableStateFlow(DateState())

    /*
     * Categories shared by the UI state and the filter sanitizer, so the two
     * consumers don't run independent repository subscriptions.
     */
    private val categories: StateFlow<List<Category>> = categoryRepository.getCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The persisted filter with ids that no longer exist already stripped. */
    private val effectiveFilter: Flow<CategoryFilter> = combine(
        userPreferencesRepository.calendarCategoryFilter,
        categories,
    ) { filter, categories ->
        sanitizeFilter(filter, categories)
    }

    init {
        // Persist the sanitized filter whenever it differs from what's stored.
        viewModelScope.launch {
            combine(
                userPreferencesRepository.calendarCategoryFilter,
                categories,
            ) { stored, categories -> stored to sanitizeFilter(stored, categories) }
                .collect { (stored, sanitized) ->
                    if (sanitized != stored) {
                        userPreferencesRepository.saveCalendarCategoryFilter(sanitized)
                    }
                }
        }
    }

    // Combine flows
    val uiState: StateFlow<CalendarUiState> = combine(
        repository.getTasks(),
        categories,
        effectiveFilter,
        userPreferencesRepository.categoriesEnabled,
        _dateState,
    ) { tasks, categories, filter, categoriesEnabled, dateState ->
        CalendarUiState.Success(
            tasksByDate = groupTasksByDate(
                tasks = tasks,
                filter = filter,
                categoriesEnabled = categoriesEnabled,
            ),
            selectedDate = dateState.selectedDate,
            today = dateState.today,
            categories = categories,
            categoriesEnabled = categoriesEnabled,
            categoryFilter = filter,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CalendarUiState.Loading
    )

    override fun onResume(owner: LifecycleOwner) {
        refreshTodayIfNeeded()
    }

    /**
     * Re-evaluates the current date when returning to the foreground.
     * Updating [today] and [selectedDate] inside a single [_dateState] avoids
     * emitting an intermediate frame where [today] has advanced while
     * [selectedDate] is still on the previous day.
     */
    fun refreshTodayIfNeeded(now: LocalDate = LocalDate.now()) {
        _dateState.update { state ->
            if (now == state.today) {
                state
            } else {
                state.copy(
                    today = now,
                    selectedDate = if (state.selectedDate == state.today) now else state.selectedDate
                )
            }
        }
    }

    val agendaViewMode = userPreferencesRepository.calendarAgendaViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarAgendaViewMode.LIST)

    fun setAgendaViewMode(mode: CalendarAgendaViewMode) {
        viewModelScope.launch { userPreferencesRepository.saveCalendarAgendaViewMode(mode) }
    }

    fun onDateSelected(date: LocalDate) {
        _dateState.update { it.copy(selectedDate = date) }
        // the combine() will automatically emit a new state every time a new date is selected
    }

    /**
     * Persists the calendar category filter. The preference flow feeds back
     * into [uiState], so the calendar dots and the agenda update together.
     */
    fun applyCategoryFilter(filter: CategoryFilter) {
        viewModelScope.launch {
            userPreferencesRepository.saveCalendarCategoryFilter(filter)
        }
    }

    /**
     * Returns [filter] without ids that don't exist in [categories], or
     * [CategoryFilter.All] when nothing valid is left.
     */
    private fun sanitizeFilter(
        filter: CategoryFilter,
        categories: List<Category>,
    ): CategoryFilter {
        if (filter !is CategoryFilter.Selected) return filter

        // An empty list means "not loaded yet", not "every category is gone":
        // keep the filter and let the next emission decide.
        if (categories.isEmpty()) return filter

        val existingIds = categories.mapTo(HashSet()) { it.id }
        val validIds = filter.ids intersect existingIds

        return when {
            validIds.isEmpty() -> CategoryFilter.All
            validIds.size == filter.ids.size -> filter
            else -> CategoryFilter.Selected(validIds)
        }
    }

    /**
     * Applies the category filter to the tasks before they are grouped by
     * date, so the day dots and the agenda below consume the same list.
     *
     * When categories are disabled the filter is bypassed entirely: the user
     * has no way to see or change it, so it must not hide anything.
     */
    private fun filterTasks(
        tasks: List<Task>,
        filter: CategoryFilter,
        categoriesEnabled: Boolean,
    ): List<Task> {
        if (!categoriesEnabled || filter is CategoryFilter.All) return tasks

        // The filter arrives already sanitized (see [sanitizeFilter]), so
        // every id it carries belongs to an existing category.
        val selected = (filter as CategoryFilter.Selected).ids

        return tasks.filter { task ->
            (task.categoryId ?: Category.GENERAL_ID) in selected
        }
    }

    private fun groupTasksByDate(
        tasks: List<Task>,
        filter: CategoryFilter,
        categoriesEnabled: Boolean,
    ): Map<LocalDate, List<Task>> {
        return filterTasks(tasks, filter, categoriesEnabled)
            .mapNotNull { task ->
                val dateKey = when {
                    task.dueDate != null -> {
                        Instant.ofEpochMilli(task.dueDate!!)
                            .atZone(ZoneId.of("UTC"))
                            .toLocalDate()
                    }
                    task.isDone && task.completedAt != null -> {
                        Instant.ofEpochMilli(task.completedAt!!)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                    }
                    else -> null
                }
                dateKey?.let { it to task }
            }
            .groupBy({ it.first }, { it.second })
    }

    fun toggleTaskDone(task: Task) {
        viewModelScope.launch {
            val completing = !task.isDone
            toggleTaskUseCase(task)
            if (completing) {
                reminderScheduler.cancel(task.id)
                task.subTasks.forEach { reminderScheduler.cancelSubTask(it.id) }
            }
        }
    }

    fun undoTaskToggle(originalTask: Task) {
        viewModelScope.launch {
            repository.upsertTask(
                originalTask.copy(
                    isDone = true,
                    completedAt = originalTask.completedAt
                )
            )
        }
    }
}
