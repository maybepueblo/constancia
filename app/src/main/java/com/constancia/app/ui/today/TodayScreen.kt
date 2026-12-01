package com.constancia.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.ui.components.DateStrip
import com.constancia.app.ui.components.DayProgressHeader
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitCheckRow
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.TaskRow
import com.constancia.app.ui.components.formatFull
import com.constancia.app.ui.components.relativeDayLabel
import com.constancia.app.ui.components.rememberHaptics
import com.constancia.app.ui.quickadd.QuickAddMode
import com.constancia.app.ui.quickadd.QuickAddSheet
import com.constancia.app.ui.settings.SettingsSheet
import com.constancia.app.ui.task.TaskEditorSheet
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onEditHabit: (habitId: Long) -> Unit,
    onOpenHabit: (habitId: Long) -> Unit,
    onNewHabitFull: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPersonalization: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val habitActions by viewModel.habitActions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    val haptics = rememberHaptics()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var editingTaskId by rememberSaveable { mutableStateOf<Long?>(null) }

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is TodayEvent.Justified -> resources.getString(
                    R.string.habit_justified_snackbar,
                    resources.getQuantityString(
                        R.plurals.habit_justifications_left,
                        event.remainingThisMonth,
                        event.remainingThisMonth,
                    ),
                )
                TodayEvent.JustifyLimitReached ->
                    resources.getString(R.string.habit_justify_limit, JustificationPolicy.MAX_PER_MONTH)
                TodayEvent.TaskMovedToTomorrow -> resources.getString(R.string.task_moved_tomorrow)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val ready = uiState as? TodayUiState.Ready

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    if (ready != null) {
                        Column {
                            Text(relativeDayLabel(ready.overview.date, ready.today))
                            Text(
                                ready.overview.date.formatFull(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(stringResource(R.string.nav_today))
                    }
                },
                actions = {
                    if (ready != null && !ready.overview.isToday) {
                        TextButton(onClick = viewModel::goToToday) { Text(stringResource(R.string.action_go_today)) }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.action_settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showQuickAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_new))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when (val state = uiState) {
            TodayUiState.Loading -> LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            is TodayUiState.Ready -> TodayContent(
                today = state.today,
                overview = state.overview,
                contentPadding = padding,
                onSelectDate = viewModel::selectDate,
                onToggleHabit = { item ->
                    if (item.isDone) haptics.tick() else haptics.success()
                    viewModel.onToggleHabit(item.habit.id)
                },
                onHabitLongPress = { item ->
                    haptics.tick()
                    viewModel.openHabitActions(item)
                },
                onToggleTask = { id, completed ->
                    if (completed) haptics.success() else haptics.tick()
                    viewModel.onToggleTask(id, completed)
                },
                onToggleSubtask = viewModel::onToggleSubtask,
                onRescheduleTomorrow = viewModel::onRescheduleTomorrow,
                onOpenTask = { editingTaskId = it },
            )
        }
    }

    habitActions?.let { actions ->
        HabitActionsSheet(
            state = actions,
            onDismiss = viewModel::dismissHabitActions,
            onSaveNote = { note ->
                if (!actions.item.isDone) haptics.success()
                viewModel.onSaveNote(note)
            },
            onJustify = viewModel::onJustify,
            onRemoveJustification = viewModel::onRemoveJustification,
            onEditHabit = {
                viewModel.dismissHabitActions()
                onEditHabit(actions.item.habit.id)
            },
            onViewStats = {
                viewModel.dismissHabitActions()
                onOpenHabit(actions.item.habit.id)
            },
        )
    }

    if (showQuickAdd) {
        QuickAddSheet(
            initialMode = QuickAddMode.HABIT,
            initialTaskDate = ready?.let { r -> r.overview.date.takeIf { !it.isBefore(r.today) } },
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
            onOpenHabitEditor = onNewHabitFull,
        )
    }

    editingTaskId?.let { id ->
        TaskEditorSheet(taskId = id, onDismiss = { editingTaskId = null })
    }

    if (showSettings) {
        SettingsSheet(
            onDismiss = { showSettings = false },
            onOpenBackup = {
                showSettings = false
                onOpenBackup()
            },
            onOpenPersonalization = {
                showSettings = false
                onOpenPersonalization()
            },
        )
    }
}

@Composable
private fun TodayContent(
    today: LocalDate,
    overview: DayOverview,
    contentPadding: PaddingValues,
    onSelectDate: (LocalDate) -> Unit,
    onToggleHabit: (com.constancia.app.domain.model.HabitDayItem) -> Unit,
    onHabitLongPress: (com.constancia.app.domain.model.HabitDayItem) -> Unit,
    onToggleTask: (Long, Boolean) -> Unit,
    onToggleSubtask: (Long, Boolean) -> Unit,
    onRescheduleTomorrow: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "dates") {
            DateStrip(
                selected = overview.date,
                today = today,
                onSelect = onSelectDate,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        item(key = "progress") {
            DayProgressHeader(
                completed = overview.completedCount,
                total = overview.totalCount,
                progress = overview.progress,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        if (overview.isEmpty) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Outlined.EventAvailable,
                    title = stringResource(R.string.today_empty_title),
                    body = stringResource(R.string.today_empty_body),
                )
            }
        }

        if (overview.habits.isNotEmpty()) {
            item(key = "habitsHeader") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader(stringResource(R.string.section_habits))
                    if (overview.isFuture) {
                        Text(
                            stringResource(R.string.today_future_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            items(overview.habits, key = { "habit-${it.habit.id}" }) { item ->
                HabitCheckRow(
                    item = item,
                    enabled = !overview.isFuture,
                    onToggle = { onToggleHabit(item) },
                    onLongPress = { onHabitLongPress(item) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(),
                )
            }
        }

        if (overview.tasks.isNotEmpty()) {
            item(key = "tasksHeader") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader(stringResource(R.string.section_tasks))
                }
            }
            items(overview.tasks, key = { "task-${it.id}" }) { task ->
                TaskRow(
                    task = task,
                    today = today,
                    onToggle = { onToggleTask(task.id, it) },
                    onToggleSubtask = onToggleSubtask,
                    onRescheduleTomorrow = if (overview.isToday) ({ onRescheduleTomorrow(task.id) }) else null,
                    onClick = { onOpenTask(task.id) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(),
                )
            }
        }
    }
}
