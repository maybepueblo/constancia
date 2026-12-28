package com.constancia.app.domain.usecase.task

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.model.TaskLists
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.domain.repository.ReminderRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.repository.TaskRepository
import com.constancia.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import java.time.LocalDate
import java.time.LocalTime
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
        repeat: RepeatRule? = null,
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
                repeat = repeat,
            ),
        )
        return CreateTaskResult.Success(id)
    }
}

/**
 * Completa o reabre. Una tarea que se repite deja creada la siguiente al completarse, con los mismos
 * recordatorios; si se desmarca por error, esa siguiente se retira.
 */
class ToggleTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminderRepo: ReminderRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long, completed: Boolean) {
        if (completed) {
            val nextId = repo.complete(taskId)
            reminders.dismissTaskNotification(taskId)
            if (nextId != null) {
                reminderRepo.replaceForTask(nextId, reminderRepo.getForTask(taskId).map { it.time })
                reminders.scheduleTask(nextId)
            }
        } else {
            val removedId = repo.reopen(taskId)
            if (removedId != null) reminders.dismissTaskNotification(removedId)
        }
        reminders.scheduleTask(taskId) // completada => cancela; reabierta => vuelve a programar
    }
}

class ObserveTaskUseCase @Inject constructor(private val repo: TaskRepository) {
    operator fun invoke(taskId: Long): Flow<Task?> = repo.observeTask(taskId)
}

class GetTaskUseCase @Inject constructor(private val repo: TaskRepository) {
    suspend operator fun invoke(taskId: Long): Task? = repo.getTask(taskId)
}

/** Edición de una tarea existente. */
class UpdateTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long, edit: TaskEdit): Boolean {
        if (edit.title.isBlank()) return false
        repo.updateTask(taskId, edit)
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

/** Lo necesario para deshacer un borrado (los recordatorios se borran en cascada). */
data class DeletedTask(val taskId: Long, val reminderTimes: List<LocalTime>)

class DeleteTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminderRepo: ReminderRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long): DeletedTask {
        val times = reminderRepo.getForTask(taskId).map { it.time }
        reminders.cancelTask(taskId)
        reminders.dismissTaskNotification(taskId)
        repo.deleteTask(taskId)
        return DeletedTask(taskId, times)
    }
}

class RestoreTaskUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val reminderRepo: ReminderRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(deleted: DeletedTask) {
        if (!repo.restoreDeletedTask(deleted.taskId)) return
        reminderRepo.replaceForTask(deleted.taskId, deleted.reminderTimes)
        reminders.scheduleTask(deleted.taskId)
    }
}

class ObserveTaskListsUseCase @Inject constructor(
    private val repo: TaskRepository,
    private val time: TimeProvider,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<TaskLists> = time.observeToday().flatMapLatest { today ->
        combine(
            repo.observeTodayTasks(today),
            repo.observeUpcoming(today),
            repo.observeUndated(),
        ) { todayTasks, upcoming, undated -> TaskLists(today, todayTasks, upcoming, undated) }
    }
}
