package com.constancia.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.ui.components.DateStrip
import com.constancia.app.ui.components.DayProgress
import com.constancia.app.ui.components.DayProgressBar
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitCheckRow
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.StreakCard
import com.constancia.app.ui.components.TaskRow
import com.constancia.app.ui.components.TimerCard
import com.constancia.app.ui.components.dayPartLabel
import com.constancia.app.ui.components.formatFull
import com.constancia.app.ui.components.relativeDayLabel
import com.constancia.app.ui.components.rememberHaptics
import com.constancia.app.ui.components.rememberReminderPermissionState
import com.constancia.app.ui.quickadd.QuickAddMode
import com.constancia.app.ui.quickadd.QuickAddSheet
import com.constancia.app.ui.settings.SettingsSheet
import com.constancia.app.ui.task.TaskEditorSheet
import com.constancia.app.ui.theme.LocalProgressColor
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
    onOpenMountain: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val habitActions by viewModel.habitActions.collectAsStateWithLifecycle()
    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    val haptics = rememberHaptics()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    // El temporizador avisa al terminar aunque la app esté cerrada: necesita permiso de notificaciones.
    val permissions = rememberReminderPermissionState()
    val askForTimer = { if (!permissions.notificationsAllowed) permissions.requestNotifications() }

    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var editingTaskId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is TodayEvent.NoteRemoved) {
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.habit_unmarked_with_note),
                    actionLabel = resources.getString(R.string.action_undo),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.undoToggle(event.log)
                return@collect
            }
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
                is TodayEvent.NoteRemoved -> return@collect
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
                streak = state.streak,
                contentPadding = padding,
                onSelectDate = viewModel::selectDate,
                timer = timer,
                onPauseResumeTimer = viewModel::toggleTimer,
                onStopTimer = viewModel::stopTimer,
                onTimerDue = viewModel::onTimerDue,
                onOpenMountain = onOpenMountain,
                onTapHabit = { item ->
                    if (item.habit.kind == HabitKind.TIME && !item.isDone) askForTimer()
                    if (item.isDone) haptics.tick() else haptics.success()
                    viewModel.onTapHabit(item, state.overview.date)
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
                viewModel.onSaveNote(note)
            },
            onAddAmount = { delta ->
                haptics.tick()
                viewModel.onAddAmount(delta)
            },
            onSetAmount = viewModel::onSetAmount,
            onStartTimer = {
                askForTimer()
                viewModel.onStartTimerFromSheet()
            },
            onToggleRelapse = viewModel::onToggleRelapse,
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
        TaskEditorSheet(
            taskId = id,
            onDismiss = { editingTaskId = null },
            onDeleted = { deleted ->
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.task_deleted),
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(deleted)
                }
            },
        )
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
    streak: GlobalStreak,
    contentPadding: PaddingValues,
    onSelectDate: (LocalDate) -> Unit,
    timer: ActiveTimer?,
    onPauseResumeTimer: () -> Unit,
    onStopTimer: () -> Unit,
    onTimerDue: () -> Unit,
    onOpenMountain: () -> Unit,
    onTapHabit: (HabitDayItem) -> Unit,
    onHabitLongPress: (HabitDayItem) -> Unit,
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
        if (timer != null) {
            item(key = "timer") {
                TimerCard(
                    habit = timer.habit,
                    timer = timer.state,
                    onPauseResume = onPauseResumeTimer,
                    onStop = onStopTimer,
                    onDue = onTimerDue,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        val day = DayProgress(overview.completedCount, overview.totalCount, overview.progress)
        if (overview.isToday && streak.hasHabits) {
            item(key = "streak") {
                StreakCard(streak, onClick = onOpenMountain, day = day, modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else if (day.total > 0) {
            item(key = "progress") {
                DayProgressBar(day, LocalProgressColor.current, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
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
            val row: @Composable LazyItemScope.(HabitDayItem) -> Unit = { item ->
                HabitCheckRow(
                    item = item,
                    enabled = !overview.isFuture,
                    onTap = { onTapHabit(item) },
                    onLongPress = { onHabitLongPress(item) },
                    timerRunning = timer?.state?.isRunning == true && timer.state.habitId == item.habit.id,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(),
                )
            }
            if (overview.routines.isEmpty()) {
                items(overview.habits, key = { "habit-${it.habit.id}" }) { row(it) }
            } else {
                overview.routines.forEach { (part, habits) ->
                    item(key = "routine-$part") { RoutineHeader(part, habits) }
                    items(habits, key = { "habit-${it.habit.id}" }) { row(it) }
                }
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

/** Cabecera de una rutina con lo que llevas hecho de ella. */
@Composable
private fun RoutineHeader(part: DayPart, habits: List<HabitDayItem>) {
    val total = habits.count { it.countsTowardsDay }
    val done = habits.count { it.countsTowardsDay && it.isDone }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
    ) {
        Icon(
            when (part) {
                DayPart.MORNING -> Icons.Outlined.WbTwilight
                DayPart.AFTERNOON -> Icons.Outlined.WbSunny
                DayPart.NIGHT -> Icons.Outlined.Bedtime
                DayPart.ANY -> Icons.Outlined.Schedule
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(dayPartLabel(part), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (total > 0) {
            Text(
                stringResource(R.string.task_subtasks_progress, done, total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
