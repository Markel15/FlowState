package com.markel.flowstate.feature.flow.tasks

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markel.flowstate.core.data.UserPreferencesRepository
import com.markel.flowstate.core.domain.Category
import com.markel.flowstate.core.domain.CategoryRepository
import com.markel.flowstate.core.domain.Priority
import com.markel.flowstate.core.domain.SubTask
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.core.domain.TaskRepository
import com.markel.flowstate.core.domain.usecase.tasks.DeleteTaskUseCase
import com.markel.flowstate.core.domain.usecase.tasks.ToggleTaskUseCase
import com.markel.flowstate.core.notifications.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * ViewModel exclusive for TaskEditorScreen.
 *
 * Separating it from TaskViewModel (which lives in FlowScreen/Tasks) prevents crashes:
 *
 * Possible crash because TaskViewModel was obtained with hiltViewModel() in both FlowScreen
 * and TaskEditorScreen. By navigating quickly, the editor's backstack entry was destroyed
 * while FlowScreen was still trying to access the same ViewModel, causing conflicts.
 *
 * With a dedicated ViewModel per screen, each lives and dies with its NavBackStackEntry and solves that problem.
 */
sealed interface TaskEditorState {
    data object Loading : TaskEditorState
    data class Ready(
        val task: Task,
        /** Increments only for fields handled by the debounced autosave. */
        val autosaveRevision: Long = 0,
        /** Highest autosave revision confirmed by the repository. */
        val savedRevision: Long = 0
    ) : TaskEditorState
    data object NotFound : TaskEditorState
    data class Error(val cause: Throwable) : TaskEditorState
}

val TaskEditorState.taskOrNull: Task?
    get() = (this as? TaskEditorState.Ready)?.task

@HiltViewModel
class TaskEditorViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val toggleTaskUseCase: ToggleTaskUseCase,
    private val deleteTaskUseCase: DeleteTaskUseCase,
    private val reminderScheduler: ReminderScheduler,
    private val categoryRepository: CategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _editor = MutableStateFlow<TaskEditorState>(TaskEditorState.Loading)
    val editor: StateFlow<TaskEditorState> = _editor.asStateFlow()

    /**
     * Editing state for the task's title, hoisted into the ViewModel as recommended
     * by Google's state-based text field migration guide. The UI binds it directly
     * to BasicTextField(state = titleState). Edits flow into the Ready draft through
     * the snapshotFlow collector in init, feeding the same revision/autosave
     * machinery as every other field.
     */
    val titleState = TextFieldState()

    /** Same as [titleState], for the task's description. */
    val descriptionState = TextFieldState()

    private var loadTaskJob: Job? = null
    private var autosaveJob: Job? = null

    /**
     * Serializes task writes coming from autosave and immediate actions such
     * as changing a category or reminder. Each write reads the latest editor
     * snapshot while holding the lock, so a stale composable callback cannot
     * overwrite a newer field.
     */
    private val taskMutationMutex = Mutex()

    /** Last snapshot successfully written, used as the alarm reconciliation baseline. */
    private var persistedTask: Task? = null

    private var isDeleted = false

    /** User categories, exposed so the editor can populate the category selector. */
    val categories: StateFlow<List<Category>> = categoryRepository.getCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Whether category tabs are enabled — the selector is only shown when true. */
    val categoriesEnabled: StateFlow<Boolean> = userPreferencesRepository.categoriesEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val generalCategoryName: StateFlow<String?> = userPreferencesRepository.generalCategoryName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // TextFieldState → Ready.task. updateReadyTask ignores emissions while the
        // editor is not Ready and emissions equal to the current draft (e.g. the
        // initial seeding in loadTask), so loading a task never schedules a save.
        viewModelScope.launch {
            snapshotFlow { titleState.text.toString() }.collect { text ->
                updateReadyTask(autosave = true) { it.copy(title = text) }
            }
        }
        viewModelScope.launch {
            snapshotFlow { descriptionState.text.toString() }.collect { text ->
                updateReadyTask(autosave = true) { it.copy(description = text) }
            }
        }
    }

    /** Loads one task and represents every outcome explicitly in editor state. */
    fun loadTask(taskId: Int) {
        loadTaskJob?.cancel()
        autosaveJob?.cancel()
        autosaveJob = null
        isDeleted = false
        persistedTask = null
        _editor.value = TaskEditorState.Loading
        titleState.clearText()
        descriptionState.clearText()
        loadTaskJob = viewModelScope.launch {
            try {
                val task = repository.getTaskById(taskId)
                _editor.value = if (task == null) {
                    persistedTask = null
                    TaskEditorState.NotFound
                } else {
                    persistedTask = task
                    TaskEditorState.Ready(task)
                }
                if (task != null) {
                    // Seed the hoisted text states after publishing the draft, so the
                    // collectors observe text equal to the draft and do not autosave.
                    titleState.setTextAndPlaceCursorAtEnd(task.title)
                    descriptionState.setTextAndPlaceCursorAtEnd(task.description)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (cause: Throwable) {
                _editor.value = TaskEditorState.Error(cause)
            }
        }
    }

    /** Immediately persists editor changes that are not handled by the autosave debounce. */
    fun saveTask() {
        autosaveJob?.cancel()
        autosaveJob = null
        viewModelScope.launch { persistCurrentDraft() }
    }

    /**
     * Cancels the pending debounce, waits for any write already in progress, and
     * persists the latest draft before a normal back navigation.
     *
     * Returns false on persistence failure so the UI can remain in the editor.
     */
    suspend fun flushPendingChanges(): Boolean {
        return try {
            if (isDeleted) return true
            while (true) {
                cancelPendingAutosave()

                val flushed = taskMutationMutex.withLock {
                    // Deletion may have completed while this flush waited for the mutex.
                    if (isDeleted) return@withLock true

                    val task = currentDraftTask() ?: return@withLock true
                    // A blank title is not persisted.
                    if (task.title.isBlank() || task == persistedTask) {
                        return@withLock true
                    }

                    persistCurrentDraftLocked()

                    // An edit may have arrived while the repository write was suspended.
                    // Loop and save that newer snapshot before allowing navigation.
                    val latestTask = currentDraftTask()
                    latestTask == null || latestTask.title.isBlank() || latestTask == persistedTask
                }

                if (flushed) break
            }
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }

    fun updatePriority(value: Priority) =
        updateReadyTask(autosave = true) { it.copy(priority = value) }

    fun updateDueDate(value: Long?) =
        updateReadyTask(autosave = true) { it.copy(dueDate = value, dueTimeMinutes = if (value == null) null else it.dueTimeMinutes) }

    fun updateSubTasks(value: List<SubTask>) =
        updateReadyTask(autosave = true) { it.copy(subTasks = value) }

    /**
     * Moves the task being edited to a different category.
     *
     * Pass [Category.GENERAL_ID] to move the task to the default (General)
     * category. The change is persisted immediately and the editor state is
     * updated so the selector reflects the new value.
     */
    fun updateCategory(categoryId: Int?) {
        val normalizedCategoryId = categoryId ?: Category.GENERAL_ID
        updateReadyTask { it.copy(categoryId = normalizedCategoryId) }

        saveTask()
    }

    fun updateDueTime(value: Int?) = updateReadyTask(autosave = true) {
        it.copy(dueTimeMinutes = if (it.dueDate != null) value?.takeIf { time -> time in 0..1439 } else null)
    }

    fun updateReminderTime(value: Long?) {
        val effectiveValue = if (value != null && value > System.currentTimeMillis()) value else null
        updateReadyTask { it.copy(reminderTime = effectiveValue) }

        saveTask()
    }

    fun toggleDone() {
        if (isDeleted) return  // avoids to recreate a task if is deleted
        if (_editor.value.taskOrNull == null) return

        viewModelScope.launch {
            taskMutationMutex.withLock {
                if (isDeleted) return@withLock  // double safeguard if the task was deleted waiting for lock
                val current = currentDraftTask() ?: return@withLock
                val original = persistedTask ?: current
                val updatedTask = toggleTaskUseCase(current)

                persistedTask = updatedTask
                updateReadyTask { updatedTask }
                reconcileTaskAlarm(original = original, updated = updatedTask)
                reconcileSubTaskAlarms(original = original, updated = updatedTask)
            }
        }
    }

    /** Leaves Ready, cancels the debounce, and serializes deletion with task writes. */
    suspend fun deleteCurrentTask(): Boolean {
        val ready = _editor.value as? TaskEditorState.Ready ?: return false

        return try {
            cancelPendingAutosave()
            taskMutationMutex.withLock {
                val task = _editor.value.taskOrNull ?: return@withLock false
                reminderScheduler.cancel(task.id)
                (task.subTasks + persistedTask?.subTasks.orEmpty())
                    .distinctBy { it.id }
                    .forEach { reminderScheduler.cancelSubTask(it.id) }

                deleteTaskUseCase(task)
                persistedTask = null
                isDeleted = true
            }
            true
        } catch (cancellation: CancellationException) {
            restoreAfterDeleteFailure(ready)
            throw cancellation
        } catch (_: Exception) {
            restoreAfterDeleteFailure(ready)
            false
        }
    }

    private fun restoreAfterDeleteFailure(ready: TaskEditorState.Ready) {
        val task = currentDraftTask() ?: return
        if (task != persistedTask) scheduleAutosave()
    }


    // ── Internal ──────────────────────────────────────────────────────────────

    /**
     * Latest draft with text read directly from the hoisted TextFieldStates, so a
     * save/flush never depends on the snapshotFlow collectors having run yet (e.g.
     * back pressed in the same frame as the last keystroke).
     */
    private fun currentDraftTask(): Task? {
        val ready = _editor.value as? TaskEditorState.Ready ?: return null
        return ready.task.copy(
            title = titleState.text.toString(),
            description = descriptionState.text.toString()
        )
    }

    private fun updateReadyTask(
        autosave: Boolean = false,
        transform: (Task) -> Task
    ) {
        var changed = false
        _editor.update { state ->
            if (state !is TaskEditorState.Ready) return@update state
            val updated = transform(state.task)
            if (updated == state.task) return@update state

            changed = true
            state.copy(
                task = updated,
                autosaveRevision = if (autosave) state.autosaveRevision + 1 else state.autosaveRevision
            )
        }

        // Keep coroutine scheduling outside update(), whose reducer may retry.
        if (autosave && changed) scheduleAutosave()
    }

    /** Restarts the debounce so rapid edits result in one save of the latest draft. */
    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            // Clear the debounce handle before I/O so a new edit does not cancel
            // an upsert that has already started.
            autosaveJob = null
            persistCurrentDraft()
        }
    }

    /**
     * Reads the draft after acquiring the lock. Persistence never publishes
     * its snapshot back into editor state, so an older save cannot replace an
     * edit made while Room was suspended.
     */
    private suspend fun persistCurrentDraft() {
        taskMutationMutex.withLock { persistCurrentDraftLocked() }
    }

    /** Must be called while holding [taskMutationMutex]. */
    private suspend fun persistCurrentDraftLocked() {
        if (isDeleted) return
        val ready = _editor.value as? TaskEditorState.Ready ?: return
        val task = currentDraftTask() ?: return
        val revision = ready.autosaveRevision
        if (task.title.isBlank()) return
        val original = persistedTask ?: task

        repository.upsertTask(task)
        reconcileTaskAlarm(original = original, updated = task)
        reconcileSubTaskAlarms(original = original, updated = task)
        persistedTask = task

        // Mark only the revision represented by this persisted snapshot. If
        // the user edited during the Room write, the newer draft stays dirty.
        _editor.update { current ->
            if (current is TaskEditorState.Ready && current.task.id == task.id) {
                current.copy(savedRevision = maxOf(current.savedRevision, revision))
            } else {
                current
            }
        }
    }

    /** Cancels only a pending debounce; an active write is awaited through the Mutex. */
    private suspend fun cancelPendingAutosave() {
        val pendingJob = autosaveJob
        autosaveJob = null
        pendingJob?.cancelAndJoin()
    }

    /** Replaces the task alarm when its time or displayed content changed. */
    private fun reconcileTaskAlarm(original: Task, updated: Task) {
        val alarmChanged = original.reminderTime != updated.reminderTime ||
            original.title != updated.title ||
            original.description != updated.description
        if (!alarmChanged) return

        reminderScheduler.cancel(updated.id)
        val reminderTime = updated.reminderTime
        if (!updated.isDone && reminderTime != null && reminderTime > System.currentTimeMillis()) {
            reminderScheduler.schedule(
                updated.id,
                updated.title,
                updated.description,
                reminderTime
            )
        }
    }

    /**
     * Diffs old vs new subtask list to cancel removed alarms and schedule new ones.
     * Only touches alarms for subtasks whose reminderTime actually changed.
     */
    private fun reconcileSubTaskAlarms(original: Task, updated: Task) {
        val now = System.currentTimeMillis()
        val oldMap = original.subTasks.associateBy { it.id }
        val newMap = updated.subTasks.associateBy { it.id }

        // Canceled or removed subtasks
        oldMap.forEach { (id, old) ->
            if (old.reminderTime != null && newMap[id]?.reminderTime != old.reminderTime) {
                reminderScheduler.cancelSubTask(id)
            }
        }

        // New or updated reminders
        newMap.forEach { (id, new) ->
            val oldReminder = oldMap[id]?.reminderTime
            val newReminder = new.reminderTime
            if (newReminder != null &&
                newReminder != oldReminder &&
                newReminder > now
            ) {
                reminderScheduler.scheduleSubTask(id, new.title, newReminder)
            }
        }
    }

    private companion object {
        const val AUTOSAVE_DEBOUNCE_MS = 600L
    }
}
