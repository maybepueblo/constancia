package com.constancia.app.ui.task

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskLists
import com.constancia.app.domain.usecase.task.DeleteTaskUseCase
import com.constancia.app.domain.usecase.task.DeletedTask
import com.constancia.app.domain.usecase.task.ObserveTaskListsUseCase
import com.constancia.app.domain.usecase.task.RescheduleTaskToTomorrowUseCase
import com.constancia.app.domain.usecase.task.RestoreTaskUseCase
import com.constancia.app.domain.usecase.task.ToggleSubtaskUseCase
import com.constancia.app.domain.usecase.task.ToggleTaskUseCase
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.TaskRow
import com.constancia.app.ui.components.rememberHaptics
import com.constancia.app.ui.quickadd.QuickAddMode
import com.constancia.app.ui.quickadd.QuickAddSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class TaskListViewModel @Inject constructor(
    observeTaskLists: ObserveTaskListsUseCase,
    private val toggleTask: ToggleTaskUseCase,
    private val toggleSubtask: ToggleSubtaskUseCase,
    private val rescheduleToTomorrow: RescheduleTaskToTomorrowUseCase,
    private val deleteTask: DeleteTaskUseCase,
    private val restoreTask: RestoreTaskUseCase,
) : ViewModel() {
    val lists: StateFlow<TaskLists?> =
        observeTaskLists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onToggle(id: Long, completed: Boolean) = viewModelScope.launch { toggleTask(id, completed) }
    fun onToggleSubtask(id: Long, completed: Boolean) = viewModelScope.launch { toggleSubtask(id, completed) }
    fun onRescheduleTomorrow(id: Long) = viewModelScope.launch { rescheduleToTomorrow(id) }
    suspend fun delete(id: Long): DeletedTask = deleteTask(id)
    fun undoDelete(task: DeletedTask) = viewModelScope.launch { restoreTask(task) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    onOpenHabitEditor: () -> Unit,
    viewModel: TaskListViewModel = hiltViewModel(),
) {
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var editingTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    val onOpenTask: (Long) -> Unit = { editingTaskId = it }
    val offerUndo: suspend (DeletedTask) -> Unit = { deleted ->
        val result = snackbarHostState.showSnackbar(
            message = resources.getString(R.string.task_deleted),
            actionLabel = resources.getString(R.string.action_undo),
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(deleted)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tasks_title)) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showQuickAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_new))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val data = lists ?: return@Scaffold
        val isEmpty = data.todayAndOverdue.isEmpty() && data.upcoming.isEmpty() && data.undated.isEmpty()
        if (isEmpty) {
            EmptyState(
                icon = Icons.Outlined.TaskAlt,
                title = stringResource(R.string.tasks_empty_title),
                body = stringResource(R.string.tasks_empty_body),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        val onToggle: (Long, Boolean) -> Unit = { id, completed ->
            if (completed) haptics.success() else haptics.tick()
            viewModel.onToggle(id, completed)
        }
        val onDelete: (Long) -> Unit = { id ->
            scope.launch { offerUndo(viewModel.delete(id)) }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            taskSection(
                key = "today",
                title = R.string.tasks_section_today,
                tasks = data.todayAndOverdue,
                today = data.today,
                showDueDate = false,
                onToggle = onToggle,
                onToggleSubtask = { id, c -> viewModel.onToggleSubtask(id, c) },
                onReschedule = { viewModel.onRescheduleTomorrow(it) },
                onDelete = onDelete,
                onOpen = onOpenTask,
            )
            taskSection(
                key = "upcoming",
                title = R.string.tasks_section_upcoming,
                tasks = data.upcoming,
                today = data.today,
                showDueDate = true,
                onToggle = onToggle,
                onToggleSubtask = { id, c -> viewModel.onToggleSubtask(id, c) },
                onReschedule = null,
                onDelete = onDelete,
                onOpen = onOpenTask,
            )
            taskSection(
                key = "undated",
                title = R.string.tasks_section_undated,
                tasks = data.undated,
                today = data.today,
                showDueDate = false,
                onToggle = onToggle,
                onToggleSubtask = { id, c -> viewModel.onToggleSubtask(id, c) },
                onReschedule = { viewModel.onRescheduleTomorrow(it) },
                onDelete = onDelete,
                onOpen = onOpenTask,
            )
        }
    }

    editingTaskId?.let { id ->
        TaskEditorSheet(
            taskId = id,
            onDismiss = { editingTaskId = null },
            onDeleted = { scope.launch { offerUndo(it) } },
        )
    }

    if (showQuickAdd) {
        QuickAddSheet(
            initialMode = QuickAddMode.TASK,
            onDismiss = { showQuickAdd = false },
            onCreated = { mode ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        resources.getString(
                            if (mode == QuickAddMode.HABIT) R.string.habit_created else R.string.task_created,
                        ),
                    )
                }
            },
            onOpenHabitEditor = onOpenHabitEditor,
        )
    }
}

private fun LazyListScope.taskSection(
    key: String,
    title: Int,
    tasks: List<Task>,
    today: LocalDate,
    showDueDate: Boolean,
    onToggle: (Long, Boolean) -> Unit,
    onToggleSubtask: (Long, Boolean) -> Unit,
    onReschedule: ((Long) -> Unit)?,
    onDelete: (Long) -> Unit,
    onOpen: (Long) -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "header-$key") { SectionHeader(stringResource(title)) }
    items(tasks, key = { "task-${it.id}" }) { task ->
        TaskRow(
            task = task,
            today = today,
            showDueDate = showDueDate,
            onToggle = { onToggle(task.id, it) },
            onToggleSubtask = onToggleSubtask,
            onRescheduleTomorrow = onReschedule?.let { reschedule -> { reschedule(task.id) } },
            onDelete = { onDelete(task.id) },
            onClick = { onOpen(task.id) },
            modifier = Modifier.animateItem(),
        )
    }
}
