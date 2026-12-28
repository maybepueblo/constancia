package com.constancia.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.usecase.habit.GetRemainingJustificationsUseCase
import com.constancia.app.domain.usecase.habit.JustifyDayUseCase
import com.constancia.app.domain.usecase.habit.JustifyResult
import com.constancia.app.domain.usecase.habit.LogAmountUseCase
import com.constancia.app.domain.usecase.habit.ObserveActiveHabitsUseCase
import com.constancia.app.domain.usecase.habit.RemoveJustificationUseCase
import com.constancia.app.domain.usecase.habit.RestoreLogUseCase
import com.constancia.app.domain.usecase.habit.SaveHabitNoteUseCase
import com.constancia.app.domain.usecase.habit.ToggleHabitUseCase
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import com.constancia.app.domain.usecase.stats.ObserveGlobalStreakUseCase
import com.constancia.app.domain.usecase.task.DeletedTask
import com.constancia.app.domain.usecase.task.RescheduleTaskToTomorrowUseCase
import com.constancia.app.domain.usecase.task.RestoreTaskUseCase
import com.constancia.app.domain.usecase.task.RollOverOverdueTasksUseCase
import com.constancia.app.domain.usecase.task.ToggleSubtaskUseCase
import com.constancia.app.domain.usecase.task.ToggleTaskUseCase
import com.constancia.app.domain.usecase.today.ObserveDayOverviewUseCase
import com.constancia.app.timer.HabitTimer
import com.constancia.app.timer.TimerState
import com.constancia.app.ui.components.countsByTap
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface TodayUiState {
    data object Loading : TodayUiState
    data class Ready(
        val today: LocalDate,
        val overview: DayOverview,
        val streak: GlobalStreak,
    ) : TodayUiState
}

/** Estado del bottom sheet de pulsación larga sobre un hábito. */
data class HabitActionsState(
    val item: HabitDayItem,
    val date: LocalDate,
    val remainingJustifications: Int,
    /** Se puede cronometrar: es hoy y aún falta tiempo. */
    val canTime: Boolean = false,
)

/** Temporizador en marcha con su hábito. */
data class ActiveTimer(val habit: Habit, val state: TimerState)

sealed interface TodayEvent {
    data class Justified(val remainingThisMonth: Int) : TodayEvent
    data object JustifyLimitReached : TodayEvent
    data object TaskMovedToTomorrow : TodayEvent

    /** Se desmarcó un hábito que tenía nota: se ofrece deshacer. */
    data class NoteRemoved(val log: HabitLog) : TodayEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val time: TimeProvider,
    private val observeDayOverview: ObserveDayOverviewUseCase,
    private val toggleHabit: ToggleHabitUseCase,
    private val saveHabitNote: SaveHabitNoteUseCase,
    private val justifyDay: JustifyDayUseCase,
    private val removeJustification: RemoveJustificationUseCase,
    private val remainingJustifications: GetRemainingJustificationsUseCase,
    private val toggleTask: ToggleTaskUseCase,
    private val toggleSubtask: ToggleSubtaskUseCase,
    private val rescheduleToTomorrow: RescheduleTaskToTomorrowUseCase,
    private val rollOverOverdueTasks: RollOverOverdueTasksUseCase,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val observeGlobalStreak: ObserveGlobalStreakUseCase,
    private val restoreLog: RestoreLogUseCase,
    private val restoreTask: RestoreTaskUseCase,
    private val logAmount: LogAmountUseCase,
    private val habitTimer: HabitTimer,
    observeActiveHabits: ObserveActiveHabitsUseCase,
) : ViewModel() {

    /** Día elegido en la tira; null = hoy, y así sigue al cambio de día con la app abierta. */
    private val pickedDate = MutableStateFlow<LocalDate?>(null)
    private val selectedDate: LocalDate get() = pickedDate.value ?: time.today()

    val uiState: StateFlow<TodayUiState> = combine(
        // Al abrir y en cada cambio de día: tareas vencidas e hitos.
        time.observeToday().onEach { viewModelScope.launch { startOfDay() } },
        pickedDate,
    ) { today, picked -> today to (picked ?: today) }
        .flatMapLatest { (today, date) ->
            combine(observeDayOverview(date, today), observeGlobalStreak(today)) { overview, streak ->
                TodayUiState.Ready(today, overview, streak)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState.Loading)

    val timer: StateFlow<ActiveTimer?> = combine(habitTimer.state, observeActiveHabits()) { state, habits ->
        state?.let { s -> habits.firstOrNull { it.id == s.habitId }?.let { ActiveTimer(it, s) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _habitActions = MutableStateFlow<HabitActionsState?>(null)

    /** El hábito se toma de la lista en vivo: al sumar desde la hoja, la cantidad se actualiza. */
    val habitActions: StateFlow<HabitActionsState?> = combine(_habitActions, uiState) { actions, ui ->
        val overview = (ui as? TodayUiState.Ready)?.overview?.takeIf { it.date == actions?.date }
        val live = overview?.habits?.firstOrNull { it.habit.id == actions?.item?.habit?.id }
        val item = live ?: actions?.item
        if (actions == null || item == null) {
            null
        } else {
            actions.copy(
                item = item,
                canTime = item.habit.kind == HabitKind.TIME && !item.isDone && actions.date == time.today(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = Channel<TodayEvent>(Channel.BUFFERED)
    val events: Flow<TodayEvent> = _events.receiveAsFlow()

    private suspend fun startOfDay() {
        rollOverOverdueTasks()
        evaluateMilestones.all()
    }

    fun selectDate(date: LocalDate) {
        pickedDate.value = date.takeIf { it != time.today() }
    }

    fun goToToday() {
        pickedDate.value = null
    }

    /** [date] es el día que se ve en pantalla, no "hoy": puede haber pasado la medianoche. */
    fun onToggleHabit(habitId: Long, date: LocalDate) {
        viewModelScope.launch {
            val result = toggleHabit(habitId, date) ?: return@launch
            result.lost?.let { _events.send(TodayEvent.NoteRemoved(it)) }
        }
    }

    /**
     * Toque en un hábito: marcar, sumar uno o cronometrar según el tipo. Cuando un toque podría
     * borrar o confundir (cantidad ya cumplida, recaídas, objetivos grandes) abre las opciones.
     */
    fun onTapHabit(item: HabitDayItem, date: LocalDate) {
        val habit = item.habit
        val running = timer.value?.state?.takeIf { it.habitId == habit.id }
        when {
            habit.kind == HabitKind.CHECK -> onToggleHabit(habit.id, date)
            habit.countsByTap && !item.isDone -> viewModelScope.launch { logAmount.add(habit.id, date, 1) }
            habit.kind == HabitKind.TIME && running != null -> toggleTimer()
            habit.kind == HabitKind.TIME && !item.isDone && date == time.today() -> startTimer(habit.id)
            else -> openHabitActions(item)
        }
    }

    fun onAddAmount(delta: Int) = withActions { logAmount.add(it.item.habit.id, it.date, delta) }
    fun onSetAmount(amount: Int) = withActions { logAmount.set(it.item.habit.id, it.date, amount) }
    fun onToggleRelapse() = withActions { toggleHabit(it.item.habit.id, it.date) }

    private fun withActions(block: suspend (HabitActionsState) -> Unit) {
        val state = _habitActions.value ?: return
        viewModelScope.launch { block(state) }
    }

    fun onStartTimerFromSheet() {
        val state = _habitActions.value ?: return
        dismissHabitActions()
        startTimer(state.item.habit.id)
    }

    private fun startTimer(habitId: Long) {
        viewModelScope.launch { habitTimer.start(habitId) }
    }

    fun toggleTimer() {
        viewModelScope.launch {
            if (timer.value?.state?.isRunning == true) habitTimer.pause() else habitTimer.resume()
        }
    }

    fun stopTimer() {
        viewModelScope.launch { habitTimer.stop() }
    }

    fun onTimerDue() {
        viewModelScope.launch { habitTimer.finishIfDue() }
    }

    fun undoToggle(log: HabitLog) {
        viewModelScope.launch { restoreLog(log) }
    }

    fun undoDelete(task: DeletedTask) {
        viewModelScope.launch { restoreTask(task) }
    }

    fun openHabitActions(item: HabitDayItem) {
        val date = selectedDate
        viewModelScope.launch {
            _habitActions.value = HabitActionsState(
                item = item,
                date = date,
                remainingJustifications = remainingJustifications(item.habit.id, date),
            )
        }
    }

    fun dismissHabitActions() {
        _habitActions.value = null
    }

    fun onSaveNote(note: String) {
        val state = _habitActions.value ?: return
        viewModelScope.launch {
            saveHabitNote(state.item.habit.id, state.date, note)
            dismissHabitActions()
        }
    }

    fun onJustify(note: String) {
        val state = _habitActions.value ?: return
        viewModelScope.launch {
            when (val result = justifyDay(state.item.habit.id, state.date, note)) {
                is JustifyResult.Justified -> _events.send(TodayEvent.Justified(result.remainingThisMonth))
                JustifyResult.LimitReached -> _events.send(TodayEvent.JustifyLimitReached)
                JustifyResult.FutureDate -> Unit
            }
            dismissHabitActions()
        }
    }

    fun onRemoveJustification() {
        val state = _habitActions.value ?: return
        viewModelScope.launch {
            removeJustification(state.item.habit.id, state.date)
            dismissHabitActions()
        }
    }

    fun onToggleTask(taskId: Long, completed: Boolean) {
        viewModelScope.launch { toggleTask(taskId, completed) }
    }

    fun onToggleSubtask(subtaskId: Long, completed: Boolean) {
        viewModelScope.launch { toggleSubtask(subtaskId, completed) }
    }

    fun onRescheduleTomorrow(taskId: Long) {
        viewModelScope.launch {
            rescheduleToTomorrow(taskId)
            _events.send(TodayEvent.TaskMovedToTomorrow)
        }
    }
}
