package com.constancia.app.ui.task

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.domain.usecase.reminder.ObserveTaskRemindersUseCase
import com.constancia.app.domain.usecase.reminder.SaveTaskRemindersUseCase
import com.constancia.app.domain.usecase.task.AddSubtaskUseCase
import com.constancia.app.domain.usecase.task.DeleteSubtaskUseCase
import com.constancia.app.domain.usecase.task.DeleteTaskUseCase
import com.constancia.app.domain.usecase.task.DeletedTask
import com.constancia.app.domain.usecase.task.ObserveTaskUseCase
import com.constancia.app.domain.usecase.task.ToggleSubtaskUseCase
import com.constancia.app.domain.usecase.task.UpdateTaskUseCase
import com.constancia.app.ui.components.DatePickerModal
import com.constancia.app.ui.components.ReminderPermissionBanner
import com.constancia.app.ui.components.TimePickerModal
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.formatShort
import com.constancia.app.ui.components.priorityLabel
import com.constancia.app.ui.components.rememberReminderPermissionState
import com.constancia.app.ui.components.repeatLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class TaskEditorState(
    val loaded: Boolean = false,
    val title: String = "",
    val notes: String = "",
    val autoReschedule: Boolean = true,
    val dueDate: LocalDate? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val reminderTimes: List<LocalTime> = emptyList(),
    val repeat: RepeatRule? = null,
    val finished: Boolean = false,
    /** No nulo si se cerró borrando la tarea (permite deshacer). */
    val deleted: DeletedTask? = null,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class TaskEditorViewModel @Inject constructor(
    private val time: TimeProvider,
    private val observeTask: ObserveTaskUseCase,
    private val observeReminders: ObserveTaskRemindersUseCase,
    private val updateTask: UpdateTaskUseCase,
    private val saveReminders: SaveTaskRemindersUseCase,
    private val addSubtask: AddSubtaskUseCase,
    private val deleteSubtask: DeleteSubtaskUseCase,
    private val toggleSubtask: ToggleSubtaskUseCase,
    private val deleteTask: DeleteTaskUseCase,
) : ViewModel() {

    val today: LocalDate get() = time.today()
    private val taskId = MutableStateFlow<Long?>(null)

    /** Subtareas en vivo (se guardan al instante). */
    val task: StateFlow<Task?> = taskId
        .flatMapLatest { id -> if (id == null) flowOf(null) else observeTask(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(TaskEditorState())
    val state: StateFlow<TaskEditorState> = _state.asStateFlow()

    fun load(id: Long) {
        if (taskId.value == id) return
        taskId.value = id
        viewModelScope.launch {
            val task = observeTask(id).first() ?: return@launch
            val reminders = observeReminders(id).first()
            _state.value = TaskEditorState(
                loaded = true,
                title = task.title,
                notes = task.notes.orEmpty(),
                autoReschedule = task.autoReschedule,
                dueDate = task.dueDate,
                priority = task.priority,
                reminderTimes = reminders.map { it.time }.sorted(),
                repeat = task.repeat,
            )
        }
    }

    /**
     * Olvida la tarea al cerrar. El ViewModel vive tanto como la pantalla: sin esto, al reabrir la
     * misma tarea seguiría marcada como terminada y el editor se cerraría solo.
     */
    fun close() {
        taskId.value = null
        _state.value = TaskEditorState()
    }

    fun onNotesChange(value: String) = _state.update { it.copy(notes = value.take(1_000)) }
    fun onAutoRescheduleChange(value: Boolean) = _state.update { it.copy(autoReschedule = value) }
    fun onTitleChange(value: String) = _state.update { it.copy(title = value.take(120)) }
    fun onDueDateChange(date: LocalDate?) = _state.update {
        it.copy(
            dueDate = date,
            reminderTimes = if (date == null) emptyList() else it.reminderTimes,
            repeat = it.repeat.takeIf { date != null },
        )
    }

    /** Repetir necesita un punto de partida: sin fecha, empieza hoy. */
    fun onRepeatChange(rule: RepeatRule?) = _state.update {
        it.copy(repeat = rule, dueDate = if (rule != null) it.dueDate ?: today else it.dueDate)
    }
    fun onPriorityChange(priority: TaskPriority) = _state.update { it.copy(priority = priority) }
    fun addReminder(time: LocalTime) = _state.update { it.copy(reminderTimes = (it.reminderTimes + time).distinct().sorted()) }
    fun removeReminder(time: LocalTime) = _state.update { it.copy(reminderTimes = it.reminderTimes - time) }

    fun onAddSubtask(title: String) {
        val id = taskId.value ?: return
        viewModelScope.launch { addSubtask(id, title) }
    }

    fun onDeleteSubtask(id: Long) {
        viewModelScope.launch { deleteSubtask(id) }
    }

    fun onToggleSubtask(id: Long, completed: Boolean) {
        viewModelScope.launch { toggleSubtask(id, completed) }
    }

    fun save() {
        val id = taskId.value ?: return
        val s = _state.value
        viewModelScope.launch {
            if (updateTask(id, TaskEdit(s.title, s.notes, s.dueDate, s.priority, s.autoReschedule, s.repeat))) {
                saveReminders(id, s.reminderTimes)
                _state.update { it.copy(finished = true) }
            }
        }
    }

    fun delete() {
        val id = taskId.value ?: return
        viewModelScope.launch {
            val deleted = deleteTask(id)
            _state.update { it.copy(finished = true, deleted = deleted) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    taskId: Long,
    onDismiss: () -> Unit,
    onDeleted: (DeletedTask) -> Unit,
    viewModel: TaskEditorViewModel = hiltViewModel(key = "task-editor-$taskId"),
) {
    LaunchedEffect(taskId) { viewModel.load(taskId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val task by viewModel.task.collectAsStateWithLifecycle()
    val permissions = rememberReminderPermissionState()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var subtaskDraft by rememberSaveable { mutableStateOf("") }
    val today = viewModel.today

    fun close() {
        viewModel.close()
        onDismiss()
    }

    LaunchedEffect(state.finished) {
        if (state.finished) {
            val deleted = state.deleted
            close()
            deleted?.let(onDeleted)
        }
    }

    ModalBottomSheet(
        onDismissRequest = ::close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        if (!state.loaded) return@ModalBottomSheet
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.task_editor_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::delete) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.task_title_label)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.task_notes_label)) },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            // Fecha
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tomorrow = today.plusDays(1)
                FilterChip(
                    selected = state.dueDate == today,
                    onClick = { viewModel.onDueDateChange(today) },
                    label = { Text(stringResource(R.string.date_today)) },
                )
                FilterChip(
                    selected = state.dueDate == tomorrow,
                    onClick = { viewModel.onDueDateChange(tomorrow) },
                    label = { Text(stringResource(R.string.date_tomorrow)) },
                )
                FilterChip(
                    selected = state.dueDate == null,
                    onClick = { viewModel.onDueDateChange(null) },
                    label = { Text(stringResource(R.string.date_none)) },
                )
                val custom = state.dueDate?.takeIf { it != today && it != tomorrow }
                FilterChip(
                    selected = custom != null,
                    onClick = { showDatePicker = true },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    label = { Text(custom?.formatMedium() ?: stringResource(R.string.date_pick)) },
                )
            }

            RepeatPicker(state.repeat, viewModel::onRepeatChange)

            if (state.dueDate != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_auto_reschedule),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = state.autoReschedule, onCheckedChange = viewModel::onAutoRescheduleChange)
                }
            }

            // Prioridad
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quick_add_priority), style = MaterialTheme.typography.labelLarge)
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = state.priority == p,
                        onClick = { viewModel.onPriorityChange(p) },
                        label = { Text(priorityLabel(p)) },
                    )
                }
            }

            // Recordatorios
            Text(stringResource(R.string.reminders_title), style = MaterialTheme.typography.labelLarge)
            if (state.dueDate == null) {
                Text(
                    stringResource(R.string.reminder_needs_date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (state.reminderTimes.isNotEmpty()) ReminderPermissionBanner(permissions)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.reminderTimes.forEach { time ->
                        InputChip(
                            selected = false,
                            onClick = { viewModel.removeReminder(time) },
                            leadingIcon = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.reminder_remove))
                            },
                            label = { Text(time.formatShort()) },
                        )
                    }
                    TextButton(
                        onClick = {
                            if (!permissions.notificationsAllowed) permissions.requestNotifications()
                            showTimePicker = true
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text(stringResource(R.string.reminders_add))
                    }
                }
            }

            // Subtareas (se guardan al momento)
            Text(stringResource(R.string.task_subtasks), style = MaterialTheme.typography.labelLarge)
            task?.subtasks?.forEach { subtask ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = subtask.completed, onCheckedChange = { viewModel.onToggleSubtask(subtask.id, it) })
                    Text(
                        subtask.title,
                        textDecoration = if (subtask.completed) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.onDeleteSubtask(subtask.id) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_remove))
                    }
                }
            }
            OutlinedTextField(
                value = subtaskDraft,
                onValueChange = { subtaskDraft = it },
                placeholder = { Text(stringResource(R.string.quick_add_subtask_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        viewModel.onAddSubtask(subtaskDraft)
                        subtaskDraft = ""
                    },
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            viewModel.onAddSubtask(subtaskDraft)
                            subtaskDraft = ""
                        },
                    ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add)) }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = viewModel::save,
                enabled = state.title.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }

    if (showDatePicker) {
        DatePickerModal(
            initialDate = state.dueDate ?: today,
            onDismiss = { showDatePicker = false },
            onConfirm = viewModel::onDueDateChange,
        )
    }
    if (showTimePicker) {
        TimePickerModal(
            initial = LocalTime.of(9, 0),
            onDismiss = { showTimePicker = false },
            onConfirm = viewModel::addReminder,
        )
    }
}

/** "Se repite: Cada mes ▾" */
@Composable
fun RepeatPicker(selected: RepeatRule?, onSelect: (RepeatRule?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
            label = { Text(repeatLabel(selected)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf<RepeatRule?>(null) + RepeatRule.entries).forEach { rule ->
                DropdownMenuItem(
                    text = { Text(repeatLabel(rule)) },
                    onClick = {
                        onSelect(rule)
                        open = false
                    },
                )
            }
        }
    }
}
