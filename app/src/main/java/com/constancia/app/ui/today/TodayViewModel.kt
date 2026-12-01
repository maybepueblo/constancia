package com.constancia.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.usecase.habit.GetRemainingJustificationsUseCase
import com.constancia.app.domain.usecase.habit.JustifyDayUseCase
import com.constancia.app.domain.usecase.habit.JustifyResult
import com.constancia.app.domain.usecase.habit.RemoveJustificationUseCase
import com.constancia.app.domain.usecase.habit.SaveHabitNoteUseCase
import com.constancia.app.domain.usecase.habit.ToggleHabitUseCase
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import com.constancia.app.domain.usecase.task.RescheduleTaskToTomorrowUseCase
import com.constancia.app.domain.usecase.task.RollOverOverdueTasksUseCase
import com.constancia.app.domain.usecase.task.ToggleSubtaskUseCase
import com.constancia.app.domain.usecase.task.ToggleTaskUseCase
import com.constancia.app.domain.usecase.today.ObserveDayOverviewUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface TodayUiState {
    data object Loading : TodayUiState
    data class Ready(val today: LocalDate, val overview: DayOverview) : TodayUiState
}

/** Estado del bottom sheet de pulsación larga sobre un hábito. */
data class HabitActionsState(
    val item: HabitDayItem,
    val date: LocalDate,
    val remainingJustifications: Int,
)

sealed interface TodayEvent {
    data class Justified(val remainingThisMonth: Int) : TodayEvent
    data object JustifyLimitReached : TodayEvent
    data object TaskMovedToTomorrow : TodayEvent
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
) : ViewModel() {

    private val today = MutableStateFlow(time.today())
    private val selectedDate = MutableStateFlow(time.today())

    val uiState: StateFlow<TodayUiState> = combine(today, selectedDate) { t, d -> t to d }
        .flatMapLatest { (t, d) -> observeDayOverview(d).map { TodayUiState.Ready(t, it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState.Loading)

    private val _habitActions = MutableStateFlow<HabitActionsState?>(null)
    val habitActions: StateFlow<HabitActionsState?> = _habitActions.asStateFlow()

    private val _events = Channel<TodayEvent>(Channel.BUFFERED)
    val events: Flow<TodayEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            rollOverOverdueTasks()
            evaluateMilestones.all()
        }
    }

    /** Llamar en ON_RESUME: detecta cambio de día (app abierta tras medianoche) y hace rollover. */
    fun onResume() {
        val now = time.today()
        if (now != today.value) {
            if (selectedDate.value == today.value) selectedDate.value = now
            today.value = now
            // Cambio de día con la app abierta: las rachas de días libres/semanales avanzan solas.
            viewModelScope.launch { evaluateMilestones.all() }
        }
        viewModelScope.launch { rollOverOverdueTasks() }
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun goToToday() {
        selectedDate.value = today.value
    }

    fun onToggleHabit(habitId: Long) {
        viewModelScope.launch { toggleHabit(habitId, selectedDate.value) }
    }

    fun openHabitActions(item: HabitDayItem) {
        val date = selectedDate.value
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

    fun onJustify() {
        val state = _habitActions.value ?: return
        viewModelScope.launch {
            when (val result = justifyDay(state.item.habit.id, state.date)) {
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
