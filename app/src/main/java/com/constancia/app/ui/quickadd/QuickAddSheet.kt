package com.constancia.app.ui.quickadd

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.constancia.app.R
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.ui.components.DatePickerModal
import com.constancia.app.ui.components.TimePickerModal
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.formatShort
import com.constancia.app.ui.components.priorityLabel
import com.constancia.app.ui.components.rememberHaptics
import com.constancia.app.ui.components.rememberReminderPermissionState
import com.constancia.app.ui.task.RepeatPicker
import java.time.LocalDate
import java.time.LocalTime

/**
 * Alta rápida (objetivo: < 3 s). El campo recibe el foco al abrir y "Intro" guarda.
 * @param initialTaskDate fecha preseleccionada para tareas (p. ej. el día que se está viendo en Hoy).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(
    initialMode: QuickAddMode,
    onDismiss: () -> Unit,
    onCreated: (QuickAddMode) -> Unit,
    onOpenHabitEditor: () -> Unit,
    initialTaskDate: LocalDate? = null,
    viewModel: QuickAddViewModel = hiltViewModel(),
) {
    val haptics = rememberHaptics()
    val today = remember { viewModel.today() }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var text by rememberSaveable { mutableStateOf("") }
    var dueDate by rememberSaveable { mutableStateOf<LocalDate?>(initialTaskDate ?: today) }
    var priority by rememberSaveable { mutableStateOf(TaskPriority.MEDIUM) }
    var subtaskDraft by rememberSaveable { mutableStateOf("") }
    val subtasks = remember { mutableStateListOf<String>() }
    var showDatePicker by remember { mutableStateOf(false) }
    var reminderTime by rememberSaveable { mutableStateOf<LocalTime?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    val permissions = rememberReminderPermissionState()
    var repeat by rememberSaveable { mutableStateOf<RepeatRule?>(null) }
    val focusRequester = remember { FocusRequester() }

    var submitting by remember { mutableStateOf(false) }
    fun submit() {
        if (text.isBlank() || submitting) return // un doble toque no debe crear dos
        submitting = true
        val finish = {
            haptics.success()
            onCreated(mode)
            onDismiss()
        }
        when (mode) {
            QuickAddMode.HABIT -> viewModel.createHabit(text, finish)
            QuickAddMode.TASK -> {
                val allSubtasks = subtasks.toList() + listOf(subtaskDraft).filter { it.isNotBlank() }
                viewModel.createTask(text, dueDate, priority, allSubtasks, reminderTime.takeIf { dueDate != null }, repeat.takeIf { dueDate != null }, finish)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                QuickAddMode.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = mode == entry,
                        onClick = { mode = entry },
                        shape = SegmentedButtonDefaults.itemShape(index, QuickAddMode.entries.size),
                    ) {
                        Text(
                            stringResource(
                                if (entry == QuickAddMode.HABIT) R.string.quick_add_habit else R.string.quick_add_task,
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = {
                    Text(
                        stringResource(
                            if (mode == QuickAddMode.HABIT) {
                                R.string.quick_add_habit_placeholder
                            } else {
                                R.string.quick_add_task_placeholder
                            },
                        ),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            // Dentro del contenido del sheet: el TextField ya está en la composición del diálogo.
            LaunchedEffect(mode) { focusRequester.requestFocus() }

            when (mode) {
                QuickAddMode.HABIT -> {
                    Text(
                        stringResource(R.string.quick_add_habit_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenHabitEditor()
                        },
                    ) { Text(stringResource(R.string.quick_add_more_options)) }
                }

                QuickAddMode.TASK -> {
                    // Fecha
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val tomorrow = today.plusDays(1)
                        FilterChip(
                            selected = dueDate == today,
                            onClick = { dueDate = today },
                            label = { Text(stringResource(R.string.date_today)) },
                        )
                        FilterChip(
                            selected = dueDate == tomorrow,
                            onClick = { dueDate = tomorrow },
                            label = { Text(stringResource(R.string.date_tomorrow)) },
                        )
                        FilterChip(
                            selected = dueDate == null,
                            onClick = {
                                dueDate = null
                                repeat = null
                            },
                            label = { Text(stringResource(R.string.date_none)) },
                        )
                        val custom = dueDate?.takeIf { it != today && it != tomorrow }
                        FilterChip(
                            selected = custom != null,
                            onClick = { showDatePicker = true },
                            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                            label = { Text(custom?.formatMedium() ?: stringResource(R.string.date_pick)) },
                        )
                    }

                    // Recordatorio (requiere fecha)
                    if (dueDate != null) {
                        FilterChip(
                            selected = reminderTime != null,
                            onClick = {
                                if (reminderTime != null) {
                                    reminderTime = null
                                } else {
                                    if (!permissions.notificationsAllowed) permissions.requestNotifications()
                                    showTimePicker = true
                                }
                            },
                            leadingIcon = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                            label = {
                                Text(reminderTime?.formatShort() ?: stringResource(R.string.quick_add_reminder))
                            },
                        )
                    }

                    // Repetir (sin fecha no hay desde dónde contar: se pone hoy)
                    RepeatPicker(
                        selected = repeat,
                        onSelect = {
                            repeat = it
                            if (it != null && dueDate == null) dueDate = today
                        },
                    )

                    // Prioridad
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.quick_add_priority), style = MaterialTheme.typography.labelLarge)
                        TaskPriority.entries.forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(priorityLabel(p)) },
                            )
                        }
                    }

                    // Subtareas
                    subtasks.forEachIndexed { index, subtask ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("• $subtask", modifier = Modifier.weight(1f))
                            IconButton(onClick = { subtasks.removeAt(index) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_remove))
                            }
                        }
                    }
                    TextField(
                        value = subtaskDraft,
                        onValueChange = { subtaskDraft = it },
                        placeholder = { Text(stringResource(R.string.quick_add_subtask_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (subtaskDraft.isNotBlank()) {
                                    subtasks.add(subtaskDraft.trim())
                                    subtaskDraft = ""
                                }
                            },
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (subtaskDraft.isNotBlank()) {
                                        subtasks.add(subtaskDraft.trim())
                                        subtaskDraft = ""
                                    }
                                },
                            ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add)) }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Button(
                onClick = { submit() },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }

    if (showTimePicker) {
        TimePickerModal(
            initial = LocalTime.of(9, 0),
            onDismiss = { showTimePicker = false },
            onConfirm = { reminderTime = it },
        )
    }

    if (showDatePicker) {
        DatePickerModal(
            initialDate = dueDate ?: today,
            onDismiss = { showDatePicker = false },
            onConfirm = { dueDate = it },
        )
    }
}
