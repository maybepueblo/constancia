package com.constancia.app.ui.quickadd

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.domain.usecase.habit.SaveHabitResult
import com.constancia.app.domain.usecase.habit.SaveHabitUseCase
import com.constancia.app.domain.usecase.reminder.SaveTaskRemindersUseCase
import com.constancia.app.domain.usecase.task.CreateTaskResult
import com.constancia.app.domain.usecase.task.CreateTaskUseCase
import com.constancia.app.ui.components.HabitColors
import com.constancia.app.ui.components.HabitIcons
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

enum class QuickAddMode { HABIT, TASK }

@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val saveHabit: SaveHabitUseCase,
    private val createTask: CreateTaskUseCase,
    private val saveTaskReminders: SaveTaskRemindersUseCase,
    private val time: TimeProvider,
) : ViewModel() {

    fun today(): LocalDate = time.today()

    /** Hábito con valores por defecto razonables: diario, desde hoy, color aleatorio de la paleta. */
    fun createHabit(name: String, onCreated: () -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val result = saveHabit(
                Habit(
                    name = name,
                    iconKey = HabitIcons.DEFAULT_KEY,
                    colorArgb = HabitColors.all.random(),
                    startDate = time.today(),
                    frequency = HabitFrequency.Daily,
                ),
            )
            if (result is SaveHabitResult.Success) onCreated()
        }
    }

    fun createTask(
        title: String,
        dueDate: LocalDate?,
        priority: TaskPriority,
        subtasks: List<String>,
        reminderTime: LocalTime?,
        repeat: RepeatRule?,
        onCreated: () -> Unit,
    ) {
        viewModelScope.launch {
            val result = createTask(title, dueDate, priority, subtasks, repeat)
            if (result is CreateTaskResult.Success) {
                if (reminderTime != null && dueDate != null) saveTaskReminders(result.taskId, listOf(reminderTime))
                onCreated()
            }
        }
    }
}
