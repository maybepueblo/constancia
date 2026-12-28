package com.constancia.app.ui.habit.detail

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.usecase.habit.RestoreLogUseCase
import com.constancia.app.domain.usecase.habit.ToggleHabitUseCase
import com.constancia.app.domain.usecase.stats.HabitDetail
import com.constancia.app.domain.usecase.stats.ObserveHabitDetailUseCase
import com.constancia.app.ui.navigation.HabitDetailRoute
import com.constancia.app.ui.share.ShareCard
import com.constancia.app.ui.share.StreakSharer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

sealed interface HabitDetailState {
    data object Loading : HabitDetailState
    data object NotFound : HabitDetailState
    data class Ready(val detail: HabitDetail) : HabitDetailState
}

@HiltViewModel
class HabitDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val time: TimeProvider,
    observeDetail: ObserveHabitDetailUseCase,
    private val toggleHabit: ToggleHabitUseCase,
    private val restoreLog: RestoreLogUseCase,
    private val sharer: StreakSharer,
) : ViewModel() {

    val habitId: Long = savedStateHandle.toRoute<HabitDetailRoute>().habitId

    private val _noteRemoved = Channel<HabitLog>(Channel.BUFFERED)

    /** Se desmarcó un día que tenía nota: la pantalla ofrece deshacer. */
    val noteRemoved: Flow<HabitLog> = _noteRemoved.receiveAsFlow()

    val state: StateFlow<HabitDetailState> = observeDetail(habitId)
        .map { if (it == null) HabitDetailState.NotFound else HabitDetailState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailState.Loading)

    private val _month = MutableStateFlow(YearMonth.from(time.today()))
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    fun previousMonth() {
        _month.value = _month.value.minusMonths(1)
    }

    fun nextMonth() {
        if (_month.value.isBefore(YearMonth.from(time.today()))) _month.value = _month.value.plusMonths(1)
    }

    fun toggleDay(date: LocalDate) {
        viewModelScope.launch {
            val result = toggleHabit(habitId, date) ?: return@launch
            result.lost?.let { _noteRemoved.send(it) }
        }
    }

    fun share(activityContext: Context, card: ShareCard) {
        viewModelScope.launch { sharer.share(activityContext, card) }
    }

    fun restore(log: HabitLog) {
        viewModelScope.launch { restoreLog(log) }
    }
}
