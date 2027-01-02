package com.markel.flowstate.feature.calendar

import app.cash.turbine.test
import com.markel.flowstate.core.data.CalendarAgendaViewMode
import com.markel.flowstate.core.data.CategoryFilter
import com.markel.flowstate.core.data.UserPreferencesRepository
import com.markel.flowstate.core.domain.Category
import com.markel.flowstate.core.domain.CategoryRepository
import com.markel.flowstate.core.domain.Priority
import com.markel.flowstate.core.domain.Task
import com.markel.flowstate.core.domain.TaskRepository
import com.markel.flowstate.core.domain.usecase.tasks.ToggleTaskUseCase
import com.markel.flowstate.core.notifications.ReminderScheduler
import com.markel.flowstate.core.testing.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class CalendarViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository: TaskRepository = mockk(relaxed = true)
    private val categoryRepository: CategoryRepository = mockk(relaxed = true)
    private val userPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val toggleTaskUseCase: ToggleTaskUseCase = mockk(relaxed = true)
    private val reminderScheduler: ReminderScheduler = mockk(relaxed = true)
    private lateinit var viewModel: CalendarViewModel

    /**
     * Every test gets a coherent default filter setup: categories disabled
     * (the app default) and filter All, so tests that don't care about the
     * feature behave exactly like before it existed.
     */
    private fun createViewModel(
        categories: List<Category> = emptyList(),
        categoriesEnabled: Boolean = false,
        filter: CategoryFilter = CategoryFilter.All,
        storedFilter: MutableStateFlow<CategoryFilter> = MutableStateFlow(filter),
    ): MutableStateFlow<CategoryFilter> {
        coEvery { categoryRepository.getCategories() } returns flowOf(categories)
        coEvery { userPreferencesRepository.calendarAgendaViewMode } returns flowOf(CalendarAgendaViewMode.LIST)
        coEvery { userPreferencesRepository.calendarCategoryFilter } returns storedFilter
        coEvery { userPreferencesRepository.categoriesEnabled } returns flowOf(categoriesEnabled)
        // Persisting the filter feeds back into the flow, as DataStore does.
        coEvery { userPreferencesRepository.saveCalendarCategoryFilter(any()) } answers {
            storedFilter.value = firstArg()
        }
        viewModel = CalendarViewModel(
            repository,
            categoryRepository,
            userPreferencesRepository,
            toggleTaskUseCase,
            reminderScheduler,
        )
        return storedFilter
    }

    @Test
    fun changingAgendaView_persistsSelection() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel()
        viewModel.setAgendaViewMode(CalendarAgendaViewMode.DAY)
        testScheduler.advanceUntilIdle()
        coVerify { userPreferencesRepository.saveCalendarAgendaViewMode(CalendarAgendaViewMode.DAY) }
    }

    // DatePicker stores dueDate as midnight UTC of the selected calendar day
    private fun LocalDate.toDueDateMillis(): Long {
        return this.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    }

    // ToggleTaskUseCase stores completedAt as an instant (System.currentTimeMillis())
    private fun LocalDateTime.toCompletedMillis(zone: ZoneId = ZoneId.systemDefault()): Long {
        return this.atZone(zone).toInstant().toEpochMilli()
    }

    @Test
    fun initialState_loadsAndGroupsTasksCorrectlyByDate() = runTest {
        // GIVEN - Test dates
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)

        // Create tasks for each scenario:

        // 1. Task with a Due Date (Should go to 'tomorrow')
        val taskWithDueDate = Task(
            id = 1, title = "Due Task", isDone = false,
            dueDate = tomorrow.toDueDateMillis()
        )

        // 2. Completed Task without a due date (Should go to 'today' which is when it was completed)
        val taskCompleted = Task(
            id = 2, title = "Done Task", isDone = true,
            dueDate = null,
            completedAt = today.atTime(12, 0).toCompletedMillis()
        )

        // 3. Task without date and not done (Should NOT appear in the calendar)
        val taskBacklog = Task(
            id = 3, title = "Backlog Task", isDone = false,
            dueDate = null, completedAt = null
        )

        // 4. Task with both dates (According to the logic, DueDate has preference)
        val taskHybrid = Task(
            id = 4, title = "Hybrid Task", isDone = true,
            dueDate = tomorrow.toDueDateMillis(),
            completedAt = today.atTime(12, 0).toCompletedMillis()
        )

        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskWithDueDate,
                taskCompleted,
                taskBacklog,
                taskHybrid
            )
        )

        // WHEN
        createViewModel()

        // THEN
        viewModel.uiState.test {
            // Skip initial state if necessary
            val state = awaitItem()
            val successState = if (state is CalendarUiState.Loading) awaitItem() as CalendarUiState.Success else state as CalendarUiState.Success

            val map = successState.tasksByDate

            // Verify 'today'
            val tasksToday = map[today] ?: emptyList()
            Assert.assertEquals(1, tasksToday.size)
            Assert.assertEquals("Done Task", tasksToday[0].title)

            // Verify 'tomorrow'
            val tasksTomorrow = map[tomorrow] ?: emptyList()
            Assert.assertEquals(2, tasksTomorrow.size)
            // Both DueDate task and Hybrid task should be present
            Assert.assertTrue(tasksTomorrow.any { it.title == "Due Task" })
            Assert.assertTrue(tasksTomorrow.any { it.title == "Hybrid Task" })

            // Verify that the backlog task is not in the map
            val allTasksInMap = map.values.flatten()
            Assert.assertTrue(allTasksInMap.none { it.id == 3 })
        }
    }

    @Test
    fun onDateSelected_updatesSelectedDateInUiState() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel()

        val randomDate = LocalDate.of(2025, 12, 31)

        viewModel.uiState.test {
            // Initial state (today)
            val initialState = awaitItem() as CalendarUiState.Success
            Assert.assertEquals(LocalDate.now(), initialState.selectedDate)

            // Action
            viewModel.onDateSelected(randomDate)

            // New state
            val newState = awaitItem() as CalendarUiState.Success
            Assert.assertEquals(randomDate, newState.selectedDate)
        }
    }

    @Test
    fun toggleTaskDone_callsToggleUseCaseAndCancelsAlarm() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel()

        val task = Task(id = 1, title = "Test", isDone = false)

        viewModel.toggleTaskDone(task)

        coVerify { toggleTaskUseCase(task) }
        coVerify { reminderScheduler.cancel(1) }
    }

    @Test
    fun uiState_completedAfterMidnightInPositiveUtcOffset_groupsUnderLocalDate() = runTest {
        val previousTimeZone = TimeZone.getDefault()
        val madrid = ZoneId.of("Europe/Madrid")
        TimeZone.setDefault(TimeZone.getTimeZone(madrid))
        try {
            // Winter (UTC+1): 2026-11-14 00:20 local == 2026-11-13 23:20 UTC
            val winterLocalDate = LocalDate.of(2026, 11, 14)
            val winterTask = Task(
                id = 10,
                title = "Night task (winter)",
                isDone = true,
                dueDate = null,
                completedAt = LocalDateTime.of(2026, 11, 14, 0, 20).toCompletedMillis(madrid)
            )

            // Summer (UTC+2): 2026-07-15 01:30 local == 2026-07-14 23:30 UTC
            val summerLocalDate = LocalDate.of(2026, 7, 15)
            val summerTask = Task(
                id = 11,
                title = "Night task (summer)",
                isDone = true,
                dueDate = null,
                completedAt = LocalDateTime.of(2026, 7, 15, 1, 30).toCompletedMillis(madrid)
            )

            coEvery { repository.getTasks() } returns flowOf(listOf(winterTask, summerTask))
            createViewModel()

            viewModel.uiState.test {
                val state = awaitItem()
                val success = if (state is CalendarUiState.Loading) {
                    awaitItem() as CalendarUiState.Success
                } else {
                    state as CalendarUiState.Success
                }

                Assert.assertEquals(listOf(winterTask), success.tasksByDate[winterLocalDate])
                Assert.assertNull(success.tasksByDate[winterLocalDate.minusDays(1)])
                Assert.assertEquals(listOf(summerTask), success.tasksByDate[summerLocalDate])
                Assert.assertNull(success.tasksByDate[summerLocalDate.minusDays(1)])
            }
        } finally {
            TimeZone.setDefault(previousTimeZone)
        }
    }

    @Test
    fun refreshTodayIfNeeded_whenDayChanges_updatesTodayAndAdvancesDefaultSelectedDate() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel()

        viewModel.uiState.test {
            val initial = awaitItem().let {
                if (it is CalendarUiState.Loading) awaitItem() else it
            } as CalendarUiState.Success
            val tomorrow = initial.today.plusDays(1)

            // Same day is a no-op
            viewModel.refreshTodayIfNeeded(initial.today)
            expectNoEvents()

            // Midnight rollover advances both today and selectedDate (when still on previous today)
            viewModel.refreshTodayIfNeeded(tomorrow)
            val updated = awaitItem() as CalendarUiState.Success
            Assert.assertEquals(tomorrow, updated.today)
            Assert.assertEquals(tomorrow, updated.selectedDate)
        }
    }

    @Test
    fun refreshTodayIfNeeded_whenUserSelectedCustomDate_preservesSelectedDate() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel()

        viewModel.uiState.test {
            val initial = awaitItem().let {
                if (it is CalendarUiState.Loading) awaitItem() else it
            } as CalendarUiState.Success
            val customDate = initial.today.plusDays(5)
            val tomorrow = initial.today.plusDays(1)

            viewModel.onDateSelected(customDate)
            val afterSelect = awaitItem() as CalendarUiState.Success
            Assert.assertEquals(customDate, afterSelect.selectedDate)

            viewModel.refreshTodayIfNeeded(tomorrow)
            val afterMidnight = awaitItem() as CalendarUiState.Success
            Assert.assertEquals(tomorrow, afterMidnight.today)
            Assert.assertEquals(customDate, afterMidnight.selectedDate)
        }
    }

    // ── Category filter ─────────────────────────────────────────────────

    private fun taskInCategory(id: Int, categoryId: Int?, date: LocalDate): Task = Task(
        id = id,
        title = "Task $id",
        isDone = false,
        priority = Priority.NOTHING,
        dueDate = date.toDueDateMillis(),
        categoryId = categoryId,
    )

    private suspend fun app.cash.turbine.ReceiveTurbine<CalendarUiState>.awaitSuccess(): CalendarUiState.Success {
        val first = awaitItem()
        return if (first is CalendarUiState.Loading) awaitItem() as CalendarUiState.Success
        else first as CalendarUiState.Success
    }

    @Test
    fun filterAll_withCategoriesEnabled_showsEveryTask() = runTest {
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        val work = Category(id = 2, name = "Work", position = 1)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        createViewModel(
            categories = listOf(general, work),
            categoriesEnabled = true,
            filter = CategoryFilter.All,
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(
                listOf(1, 2),
                state.tasksByDate[day]?.map { it.id },
            )
        }
    }

    @Test
    fun filterSelected_showsOnlyTheSelectedCategory() = runTest {
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        val work = Category(id = 2, name = "Work", position = 1)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        createViewModel(
            categories = listOf(general, work),
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(2)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(listOf(2), state.tasksByDate[day]?.map { it.id })
        }
    }

    @Test
    fun filterSelected_withNullCategoryId_treatsTaskAsGeneral() = runTest {
        // Legacy rows only: the app normalizes null to GENERAL_ID on write.
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(taskInCategory(1, null, day))
        )
        createViewModel(
            categories = listOf(general),
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(Category.GENERAL_ID)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(listOf(1), state.tasksByDate[day]?.map { it.id })
        }
    }

    @Test
    fun categoriesDisabled_ignoresPersistedFilter() = runTest {
        // The user can't see or edit the filter when categories are off, so
        // it must never hide tasks.
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        createViewModel(
            categories = listOf(general),
            categoriesEnabled = false,
            filter = CategoryFilter.Selected(setOf(2)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(listOf(1, 2), state.tasksByDate[day]?.map { it.id })
        }
    }

    @Test
    fun filterSelected_whenEverySelectedCategoryWasDeleted_degradesToAll() = runTest {
        // Deleting the last selected category in Settings must not leave the
        // calendar silently empty forever.
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        createViewModel(
            categories = listOf(general), // category 2 no longer exists
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(2)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(listOf(1, 2), state.tasksByDate[day]?.map { it.id })
        }
    }

    @Test
    fun filterSelected_withSomeDeletedCategories_keepsTheSurvivingOnes() = runTest {
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        createViewModel(
            categories = listOf(general),
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(Category.GENERAL_ID, 2)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            // Only General survives; task 2 (deleted category) is hidden.
            Assert.assertEquals(listOf(1), state.tasksByDate[day]?.map { it.id })
        }
    }

    @Test
    fun applyCategoryFilter_persistsTheFilter() = runTest {
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel(categories = emptyList(), categoriesEnabled = true)

        viewModel.applyCategoryFilter(CategoryFilter.Selected(setOf(3)))

        coVerify { userPreferencesRepository.saveCalendarCategoryFilter(CategoryFilter.Selected(setOf(3))) }
    }

    @Test
    fun applyCategoryFilter_doesNotChangeSelectedDate() = runTest {
        val day = LocalDate.of(2026, 1, 15)
        coEvery { repository.getTasks() } returns flowOf(emptyList())

        // Mock the preference as a StateFlow that the save updates, so
        // applying the filter deterministically emits a new uiState.
        val persisted = MutableStateFlow<CategoryFilter>(CategoryFilter.All)
        coEvery { userPreferencesRepository.calendarCategoryFilter } returns persisted
        coEvery { userPreferencesRepository.categoriesEnabled } returns flowOf(true)
        coEvery { userPreferencesRepository.saveCalendarCategoryFilter(any()) } answers {
            persisted.value = firstArg()
        }
        coEvery { categoryRepository.getCategories() } returns flowOf(
            listOf(Category(id = Category.GENERAL_ID, name = "General", position = 0))
        )
        viewModel = CalendarViewModel(
            repository,
            categoryRepository,
            userPreferencesRepository,
            toggleTaskUseCase,
            reminderScheduler,
        )

        viewModel.uiState.test {
            awaitSuccess()
            viewModel.onDateSelected(day)
            Assert.assertEquals(day, awaitSuccess().selectedDate)

            viewModel.applyCategoryFilter(CategoryFilter.Selected(setOf(Category.GENERAL_ID)))
            val afterFilter = awaitSuccess()
            Assert.assertEquals(day, afterFilter.selectedDate)
            Assert.assertEquals(
                CategoryFilter.Selected(setOf(Category.GENERAL_ID)),
                afterFilter.categoryFilter,
            )
        }
    }

    // ── Orphaned ids (category deleted after being filtered) ────────────

    @Test
    fun deletingTheOnlySelectedCategory_healsTheFilterAndPersistsIt() = runTest {
        // The user filtered "Work" (id 2) and then deleted it in Settings:
        // the stored filter still carries the dead id.
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        val stored = createViewModel(
            categories = listOf(general), // category 2 no longer exists
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(2)),
        )

        viewModel.uiState.test {
            // Everything is visible again (the filter can't match anything)…
            val state = awaitSuccess()
            Assert.assertEquals(listOf(1, 2), state.tasksByDate[day]?.map { it.id })
            // …and the state reports the EFFECTIVE filter, not the phantom one,
            // so the header badge stops counting a category that is gone.
            Assert.assertEquals(CategoryFilter.All, state.categoryFilter)
        }

        // The stored value is corrected: a future category reusing id 2 can't
        // silently appear filtered (SQLite reuses freed rowids).
        Assert.assertEquals(CategoryFilter.All, stored.value)
    }

    @Test
    fun deletingOneOfSeveralSelectedCategories_dropsOnlyTheDeadId() = runTest {
        val day = LocalDate.of(2026, 1, 15)
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        coEvery { repository.getTasks() } returns flowOf(
            listOf(
                taskInCategory(1, Category.GENERAL_ID, day),
                taskInCategory(2, 2, day),
            )
        )
        val stored = createViewModel(
            categories = listOf(general),
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(Category.GENERAL_ID, 2)),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            Assert.assertEquals(listOf(1), state.tasksByDate[day]?.map { it.id })
            Assert.assertEquals(
                CategoryFilter.Selected(setOf(Category.GENERAL_ID)),
                state.categoryFilter,
            )
        }

        Assert.assertEquals(CategoryFilter.Selected(setOf(Category.GENERAL_ID)), stored.value)
    }

    @Test
    fun aValidFilter_isNotRewritten() = runTest {
        // The sanitizer must be a no-op for healthy data; otherwise every read
        // would write to DataStore.
        val general = Category(id = Category.GENERAL_ID, name = "General", position = 0)
        val work = Category(id = 2, name = "Work", position = 1)
        coEvery { repository.getTasks() } returns flowOf(emptyList())
        createViewModel(
            categories = listOf(general, work),
            categoriesEnabled = true,
            filter = CategoryFilter.Selected(setOf(Category.GENERAL_ID, 2)),
        )

        viewModel.uiState.test {
            // Success means the init sanitizer already saw the
            // (filter, categories) pair, so any (wrong) write would have
            // happened by now.
            awaitSuccess()
        }

        coVerify(exactly = 0) { userPreferencesRepository.saveCalendarCategoryFilter(any()) }
    }
}
