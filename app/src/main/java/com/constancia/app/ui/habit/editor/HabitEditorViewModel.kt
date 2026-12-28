package com.constancia.app.ui.habit.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.ReminderDraft
import com.constancia.app.domain.usecase.habit.ArchiveHabitUseCase
import com.constancia.app.domain.usecase.habit.GetHabitUseCase
import com.constancia.app.domain.usecase.habit.HabitValidationError
import com.constancia.app.domain.usecase.habit.ObserveHabitCategoriesUseCase
import com.constancia.app.domain.usecase.habit.SaveHabitResult
import com.constancia.app.domain.usecase.habit.SaveHabitUseCase
import com.constancia.app.domain.usecase.reminder.GetHabitRemindersUseCase
import com.constancia.app.domain.usecase.reminder.SaveHabitRemindersUseCase
import com.constancia.app.ui.components.HabitColors
import com.constancia.app.ui.components.HabitIcons
import com.constancia.app.ui.navigation.HabitEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class HabitEditorState(
    val habitId: Long = 0,
    val isLoading: Boolean = false,
    val name: String = "",
    val description: String = "",
    val category: String = "",
    val iconKey: String = HabitIcons.DEFAULT_KEY,
    val colorArgb: Int = HabitColors.DEFAULT,
    val startDate: LocalDate,
    val frequencyType: FrequencyType = FrequencyType.DAILY,
    val days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
    val timesPerWeek: Int = 3,
    val kind: HabitKind = HabitKind.CHECK,
    /** Texto del objetivo (unidades o minutos), tal como se escribe. */
    val target: String = "",
    val unit: String = "",
    val dayPart: DayPart = DayPart.ANY,
    /** Tipo guardado; null si es nuevo. */
    val savedKind: HabitKind? = null,
    val reminders: List<ReminderDraft> = emptyList(),
    /** Frecuencia guardada, si el hábito empezó antes de hoy; null si es nuevo. */
    val savedFrequency: HabitFrequency? = null,
    /** Aplicar el cambio de frecuencia también al historial. */
    val applyToPast: Boolean = false,
    val error: HabitValidationError? = null,
    val isSaving: Boolean = false,
    /** true tras guardar/archivar: la pantalla vuelve atrás. */
    val finished: Boolean = false,
) {
    val isEditing: Boolean get() = habitId != 0L

    /** "A evitar" cuenta al revés que el resto: cambiar de uno a otro daría la vuelta al historial. */
    fun canPick(other: HabitKind): Boolean =
        savedKind == null || (savedKind == HabitKind.AVOID) == (other == HabitKind.AVOID)

    val frequency: HabitFrequency
        get() = when (frequencyType) {
            FrequencyType.DAILY -> HabitFrequency.Daily
            FrequencyType.SPECIFIC_DAYS -> HabitFrequency.SpecificDays(days)
            FrequencyType.TIMES_PER_WEEK -> HabitFrequency.TimesPerWeek(timesPerWeek)
        }

    /** Solo importa si el hábito ya tiene historial que juzgar. */
    val frequencyChanged: Boolean get() = kind != HabitKind.AVOID && savedFrequency != null && savedFrequency != frequency
}

@HiltViewModel
class HabitEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    time: TimeProvider,
    observeCategories: ObserveHabitCategoriesUseCase,
    private val getHabit: GetHabitUseCase,
    private val saveHabit: SaveHabitUseCase,
    private val archiveHabit: ArchiveHabitUseCase,
    private val getHabitReminders: GetHabitRemindersUseCase,
    private val saveHabitReminders: SaveHabitRemindersUseCase,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<HabitEditorRoute>()

    private val _state = MutableStateFlow(
        HabitEditorState(habitId = route.habitId, isLoading = route.habitId != 0L, startDate = time.today()),
    )
    val state: StateFlow<HabitEditorState> = _state.asStateFlow()

    val categories: StateFlow<List<String>> =
        observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var original: Habit? = null

    init {
        if (route.habitId != 0L) {
            viewModelScope.launch {
                val habit = getHabit(route.habitId)
                original = habit
                val reminders = getHabitReminders(route.habitId).map { ReminderDraft(it.time, it.days) }
                _state.update { current ->
                    if (habit == null) {
                        current.copy(isLoading = false, finished = true)
                    } else {
                        current.copy(
                            isLoading = false,
                            name = habit.name,
                            description = habit.description.orEmpty(),
                            category = habit.category.orEmpty(),
                            iconKey = habit.iconKey,
                            colorArgb = habit.colorArgb,
                            startDate = habit.startDate,
                            frequencyType = when (habit.frequency) {
                                HabitFrequency.Daily -> FrequencyType.DAILY
                                is HabitFrequency.SpecificDays -> FrequencyType.SPECIFIC_DAYS
                                is HabitFrequency.TimesPerWeek -> FrequencyType.TIMES_PER_WEEK
                            },
                            days = (habit.frequency as? HabitFrequency.SpecificDays)?.days ?: current.days,
                            timesPerWeek = (habit.frequency as? HabitFrequency.TimesPerWeek)?.times ?: current.timesPerWeek,
                            reminders = reminders,
                            kind = habit.kind,
                            savedKind = habit.kind,
                            target = habit.target?.toString().orEmpty(),
                            unit = habit.unit.orEmpty(),
                            dayPart = habit.dayPart,
                            savedFrequency = habit.frequency.takeIf { habit.startDate.isBefore(current.startDate) },
                        )
                    }
                }
            }
        }
    }

    fun onNameChange(value: String) = _state.update {
        it.copy(name = value.take(60), error = it.error.takeUnless { e -> e == HabitValidationError.NAME_REQUIRED })
    }

    fun onDescriptionChange(value: String) = _state.update { it.copy(description = value.take(140)) }
    fun onCategoryChange(value: String) = _state.update { it.copy(category = value.take(30)) }
    fun onIconChange(key: String) = _state.update { it.copy(iconKey = key) }
    fun onColorChange(argb: Int) = _state.update { it.copy(colorArgb = argb) }
    fun onStartDateChange(date: LocalDate) = _state.update { it.copy(startDate = date) }
    fun onFrequencyTypeChange(type: FrequencyType) = _state.update { it.copy(frequencyType = type, error = null) }

    fun onKindChange(kind: HabitKind) = _state.update {
        if (it.canPick(kind)) it.copy(kind = kind, error = null) else it
    }

    fun onTargetChange(value: String) = _state.update {
        it.copy(target = value.filter(Char::isDigit).take(6), error = it.error.takeUnless { e -> e == HabitValidationError.TARGET_REQUIRED })
    }

    fun onUnitChange(value: String) = _state.update { it.copy(unit = value.take(20)) }
    fun onDayPartChange(part: DayPart) = _state.update { it.copy(dayPart = part) }

    fun onToggleDay(day: DayOfWeek) = _state.update {
        val days = if (day in it.days) it.days - day else it.days + day
        it.copy(days = days, error = null)
    }

    fun onTimesPerWeekChange(delta: Int) = _state.update {
        it.copy(timesPerWeek = (it.timesPerWeek + delta).coerceIn(1, HabitFrequency.MAX_TIMES_PER_WEEK))
    }

    fun onApplyToPastChange(value: Boolean) = _state.update { it.copy(applyToPast = value) }

    // ---------------------------------------------------------------- Recordatorios

    fun addReminder(time: LocalTime) = _state.update {
        val days = if (it.frequencyType == FrequencyType.SPECIFIC_DAYS && it.days.isNotEmpty()) {
            it.days
        } else {
            DayOfWeek.entries.toSet()
        }
        it.copy(reminders = (it.reminders + ReminderDraft(time, days)).sortedBy { r -> r.time })
    }

    fun updateReminderTime(index: Int, time: LocalTime) = _state.update {
        it.copy(
            reminders = it.reminders.mapIndexed { i, r -> if (i == index) r.copy(time = time) else r }
                .sortedBy { r -> r.time },
        )
    }

    fun toggleReminderDay(index: Int, day: DayOfWeek) = _state.update {
        it.copy(
            reminders = it.reminders.mapIndexed { i, r ->
                if (i != index) {
                    r
                } else {
                    val days = if (day in r.days) r.days - day else r.days + day
                    if (days.isEmpty()) r else r.copy(days = days) // al menos un día
                }
            },
        )
    }

    fun removeReminder(index: Int) = _state.update {
        it.copy(reminders = it.reminders.filterIndexed { i, _ -> i != index })
    }

    fun save() {
        val s = _state.value
        if (s.isSaving) return
        val habit = Habit(
            id = s.habitId,
            name = s.name,
            description = s.description,
            category = s.category,
            iconKey = s.iconKey,
            colorArgb = s.colorArgb,
            startDate = s.startDate,
            frequency = s.frequency,
            sortOrder = original?.sortOrder ?: 0,
            archived = original?.archived ?: false,
            kind = s.kind,
            target = s.target.toIntOrNull(),
            unit = s.unit,
            dayPart = s.dayPart,
        )
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = saveHabit(habit, applyToPast = s.applyToPast)) {
                is SaveHabitResult.Success -> {
                    saveHabitReminders(result.habitId, _state.value.reminders)
                    _state.update { it.copy(isSaving = false, finished = true) }
                }
                is SaveHabitResult.Invalid -> _state.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    fun archive() {
        val id = _state.value.habitId
        if (id == 0L) return
        viewModelScope.launch {
            archiveHabit(id)
            _state.update { it.copy(finished = true) }
        }
    }
}
