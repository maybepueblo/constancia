package com.constancia.app.domain.usecase.task

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskLists
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.repository.TaskRepository
import com.constancia.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

sealed interface CreateTaskResult {
    data class Success(val taskId: Long) : CreateTaskResult
    data object TitleRequired : CreateTaskResult
}

/** Alta rápida. Si no se indica, `autoReschedule` toma el valor por defecto de Ajustes. */
class CreateTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke(
        title: String,
        dueDate: LocalDate?,
        priority: TaskPriority,
        subtasks: List<String>,
    ): CreateTaskResult {
        if (title.isBlank()) return CreateTaskResult.TitleRequired
        val autoDefault = preferences.preferences.first().autoRescheduleByDefault
        val id = repo.createTask(
            NewTask(
                title = title,
                dueDate = dueDate,
                priority = priority,
                subtasks = subtasks,
                autoReschedule = autoDefault,
            ),
        )
        return CreateTaskResult.Success(id)
    }
}

class ToggleTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long, completed: Boolean) {
        repo.setCompleted(taskId, completed)
        if (completed) reminders.dismissTaskNotification(taskId)
        reminders.scheduleTask(taskId) // completada => cancela; reabierta => vuelve a programar
    }
}

class ObserveTaskUseCase @Inject constructor(private val repo: TaskRepository) {
    operator fun invoke(taskId: Long): Flow<Task?> = repo.observeTask(taskId)
}

class GetTaskUseCase @Inject constructor(private val repo: TaskRepository) {
    suspend operator fun invoke(taskId: Long): Task? = repo.getTask(taskId)
}

/** Edición de una tarea existente (título, fecha, prioridad). */
class UpdateTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long, title: String, dueDate: LocalDate?, priority: TaskPriority): Boolean {
        if (title.isBlank()) return false
        repo.updateTask(taskId, title.trim(), dueDate, priority)
        reminders.scheduleTask(taskId)
        return true
    }
}

class AddSubtaskUseCase @Inject constructor(private val repo: TaskRepository) {
    suspend operator fun invoke(taskId: Long, title: String) {
        if (title.isNotBlank()) repo.addSubtask(taskId, title.trim())
    }
}

class DeleteSubtaskUseCase @Inject constructor(private val repo: TaskRepository) {
    suspend operator fun invoke(subtaskId: Long) = repo.deleteSubtask(subtaskId)
}

class ToggleSubtaskUseCase @Inject constructor(private val repo: TaskRepository) {
    suspend operator fun invoke(subtaskId: Long, completed: Boolean) = repo.setSubtaskCompleted(subtaskId, completed)
}

/** Reprogramación en un toque: mueve la tarea a mañana. */
class RescheduleTaskToTomorrowUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val time: TimeProvider,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long) {
        repo.reschedule(taskId, time.today().plusDays(1))
        reminders.scheduleTask(taskId)
    }
}

/** Mueve a hoy las tareas vencidas con auto-reprogramación. Idempotente. */
class RollOverOverdueTasksUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val time: TimeProvider,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(): Int {
        val moved = repo.rollOverOverdue(time.today())
        if (moved > 0) reminders.rescheduleAll()
        return moved
    }
}

class DeleteTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long) {
        reminders.cancelTask(taskId)
        reminders.dismissTaskNotification(taskId)
        repo.deleteTask(taskId)
    }
}

class ObserveTaskListsUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val time: TimeProvider,
) {
    operator fun invoke(): Flow<TaskLists> {
        val today = time.today()
        return combine(
            repo.observeTodayTasks(today),
            repo.observeUpcoming(today),
            repo.observeUndated(),
        ) { todayTasks, upcoming, undated -> TaskLists(todayTasks, upcoming, undated) }
    }
}
