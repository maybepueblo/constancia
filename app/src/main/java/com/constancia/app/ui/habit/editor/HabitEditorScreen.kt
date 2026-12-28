package com.constancia.app.ui.habit.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.usecase.habit.HabitValidationError
import com.constancia.app.ui.components.DatePickerModal
import com.constancia.app.ui.components.HabitColors
import com.constancia.app.ui.components.HabitIcons
import com.constancia.app.ui.components.ReminderPermissionBanner
import com.constancia.app.ui.components.TimePickerModal
import com.constancia.app.ui.components.dayPartLabel
import com.constancia.app.ui.components.formatFull
import com.constancia.app.ui.components.formatShort
import com.constancia.app.ui.components.narrowName
import com.constancia.app.ui.components.readableOn
import com.constancia.app.ui.components.rememberReminderPermissionState
import java.time.DayOfWeek
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(
    onBack: () -> Unit,
    viewModel: HabitEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showArchiveDialog by rememberSaveable { mutableStateOf(false) }
    // null = sin selector; -1 = nuevo recordatorio; >= 0 = editar ese índice
    var timePickerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val permissions = rememberReminderPermissionState()

    LaunchedEffect(state.finished) {
        if (state.finished) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (state.isEditing) R.string.editor_edit_title else R.string.editor_new_title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = { showArchiveDialog = true }) {
                            Icon(Icons.Outlined.Archive, contentDescription = stringResource(R.string.editor_archive))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving && !state.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) { Text(stringResource(R.string.action_save)) }
        },
    ) { padding ->
        if (state.isLoading) {
            LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            return@Scaffold
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.editor_name)) },
                singleLine = true,
                isError = state.error == HabitValidationError.NAME_REQUIRED,
                supportingText = if (state.error == HabitValidationError.NAME_REQUIRED) {
                    { Text(stringResource(R.string.error_name_required)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            EditorSection(stringResource(R.string.editor_kind)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.kind == kind,
                            onClick = { viewModel.onKindChange(kind) },
                            enabled = state.canPick(kind),
                            label = {
                                Text(
                                    stringResource(
                                        when (kind) {
                                            HabitKind.CHECK -> R.string.kind_check
                                            HabitKind.COUNT -> R.string.kind_count
                                            HabitKind.TIME -> R.string.kind_time
                                            HabitKind.AVOID -> R.string.kind_avoid
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
                Text(
                    stringResource(
                        when (state.kind) {
                            HabitKind.CHECK -> R.string.kind_check_help
                            HabitKind.COUNT -> R.string.kind_count_help
                            HabitKind.TIME -> R.string.kind_time_help
                            HabitKind.AVOID -> R.string.kind_avoid_help
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.kind == HabitKind.COUNT || state.kind == HabitKind.TIME) {
                    val missing = state.error == HabitValidationError.TARGET_REQUIRED
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.target,
                            onValueChange = viewModel::onTargetChange,
                            label = {
                                Text(
                                    stringResource(
                                        if (state.kind == HabitKind.TIME) R.string.editor_target_minutes else R.string.editor_target,
                                    ),
                                )
                            },
                            singleLine = true,
                            isError = missing,
                            supportingText = if (missing) ({ Text(stringResource(R.string.error_target)) }) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        if (state.kind == HabitKind.COUNT) {
                            OutlinedTextField(
                                value = state.unit,
                                onValueChange = viewModel::onUnitChange,
                                label = { Text(stringResource(R.string.editor_unit)) },
                                placeholder = { Text(stringResource(R.string.editor_unit_placeholder)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            EditorSection(stringResource(R.string.editor_day_part)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayPart.entries.forEach { part ->
                        FilterChip(
                            selected = state.dayPart == part,
                            onClick = { viewModel.onDayPartChange(part) },
                            label = { Text(dayPartLabel(part)) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.description,
                onValueChange = viewModel::onDescriptionChange,
                label = { Text(stringResource(R.string.editor_description)) },
                maxLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.category,
                    onValueChange = viewModel::onCategoryChange,
                    label = { Text(stringResource(R.string.editor_category)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                val suggestions = categories.filter { it != state.category }
                if (suggestions.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { category ->
                            SuggestionChip(
                                onClick = { viewModel.onCategoryChange(category) },
                                label = { Text(category) },
                            )
                        }
                    }
                }
            }

            EditorSection(stringResource(R.string.editor_icon)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val color = Color(state.colorArgb)
                    HabitIcons.all.forEach { (key, icon) ->
                        val selected = key == state.iconKey
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) color.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow)
                                .then(
                                    if (selected) Modifier.border(2.dp, color, RoundedCornerShape(14.dp)) else Modifier,
                                )
                                .clickable { viewModel.onIconChange(key) },
                        ) {
                            Icon(
                                icon,
                                contentDescription = key,
                                tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            EditorSection(stringResource(R.string.editor_color)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitColors.all.forEach { argb ->
                        val selected = argb == state.colorArgb
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { viewModel.onColorChange(argb) },
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = readableOn(Color(argb)))
                        }
                    }
                }
            }

            EditorSection(stringResource(R.string.editor_start_date)) {
                OutlinedCard(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                        Text(state.startDate.formatFull(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            // Lo que se evita, se evita cada día: no hay frecuencia que elegir.
            if (state.kind != HabitKind.AVOID) EditorSection(stringResource(R.string.editor_frequency)) {
                val options = listOf(
                    FrequencyType.DAILY to R.string.editor_freq_daily,
                    FrequencyType.SPECIFIC_DAYS to R.string.editor_freq_days,
                    FrequencyType.TIMES_PER_WEEK to R.string.editor_freq_weekly,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (type, label) ->
                        SegmentedButton(
                            selected = state.frequencyType == type,
                            onClick = { viewModel.onFrequencyTypeChange(type) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        ) { Text(stringResource(label)) }
                    }
                }
                when (state.frequencyType) {
                    FrequencyType.DAILY -> Unit
                    FrequencyType.SPECIFIC_DAYS -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DayOfWeek.entries.forEach { day ->
                                FilterChip(
                                    selected = day in state.days,
                                    onClick = { viewModel.onToggleDay(day) },
                                    label = { Text(day.narrowName()) },
                                )
                            }
                        }
                        if (state.error == HabitValidationError.DAYS_REQUIRED) {
                            Text(
                                stringResource(R.string.error_days_required),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    FrequencyType.TIMES_PER_WEEK -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = { viewModel.onTimesPerWeekChange(-1) },
                                enabled = state.timesPerWeek > 1,
                            ) { Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.editor_decrease)) }
                            Text(
                                pluralStringResource(R.plurals.freq_times_per_week, state.timesPerWeek, state.timesPerWeek),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            FilledTonalIconButton(
                                onClick = { viewModel.onTimesPerWeekChange(+1) },
                                enabled = state.timesPerWeek < HabitFrequency.MAX_TIMES_PER_WEEK,
                            ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.editor_increase)) }
                        }
                        if (state.error == HabitValidationError.INVALID_TIMES_PER_WEEK) {
                            Text(
                                stringResource(R.string.error_times_per_week),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            if (state.frequencyChanged) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.editor_apply_past), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(
                                if (state.applyToPast) R.string.editor_apply_past_on else R.string.editor_apply_past_off,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.applyToPast, onCheckedChange = viewModel::onApplyToPastChange)
                }
            }

            EditorSection(stringResource(R.string.reminders_title)) {
                if (state.reminders.isNotEmpty()) ReminderPermissionBanner(permissions)
                if (state.reminders.isEmpty()) {
                    Text(
                        stringResource(R.string.reminders_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.reminders.forEachIndexed { index, reminder ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Alarm, contentDescription = null)
                            TextButton(onClick = { timePickerIndex = index }) {
                                Text(reminder.time.formatShort(), style = MaterialTheme.typography.titleLarge)
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { viewModel.removeReminder(index) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.reminder_remove))
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            DayOfWeek.entries.forEach { day ->
                                FilterChip(
                                    selected = day in reminder.days,
                                    onClick = { viewModel.toggleReminderDay(index, day) },
                                    label = { Text(day.narrowName()) },
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (!permissions.notificationsAllowed) permissions.requestNotifications()
                        timePickerIndex = -1
                    },
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.reminders_add))
                }
            }
        }
    }

    if (showDatePicker) {
        DatePickerModal(
            initialDate = state.startDate,
            onDismiss = { showDatePicker = false },
            onConfirm = viewModel::onStartDateChange,
        )
    }

    timePickerIndex?.let { index ->
        TimePickerModal(
            initial = state.reminders.getOrNull(index)?.time ?: LocalTime.of(20, 0),
            onDismiss = { timePickerIndex = null },
            onConfirm = { time ->
                if (index < 0) viewModel.addReminder(time) else viewModel.updateReminderTime(index, time)
            },
        )
    }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(stringResource(R.string.editor_archive_title)) },
            text = { Text(stringResource(R.string.editor_archive_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveDialog = false
                        viewModel.archive()
                    },
                ) { Text(stringResource(R.string.editor_archive)) }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EditorSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}
