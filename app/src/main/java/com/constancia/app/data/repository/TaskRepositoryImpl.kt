package com.constancia.app.data.repository

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.TaskDao
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.data.mapper.toDomain
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskRepositoryImpl @Inject constructor(
    private val taskDao: TaskDao,
    private val time: TimeProvider,
) : TaskRepository {

    private fun Flow<List<TaskWithSubtasks>>.toDomain(): Flow<List<Task>> =
        map { list -> list.map { it.toDomain() } }

    override fun observeTodayTasks(today: LocalDate): Flow<List<Task>> =
        taskDao.observeForToday(today, time.startOfDay(today), time.endOfDay(today)).toDomain()

    override fun observeTasksForDate(date: LocalDate): Flow<List<Task>> =
        taskDao.observeForDate(date).toDomain()

    override fun observeUpcoming(after: LocalDate): Flow<List<Task>> =
        taskDao.observeUpcoming(after).toDomain()

    override fun observeUndated(): Flow<List<Task>> = taskDao.observeUndated().toDomain()

    override suspend fun createTask(task: NewTask): Long {
        val now = time.now()
        return taskDao.insertWithSubtasks(
            task = TaskEntity(
                title = task.title.trim(),
                dueDate = task.dueDate,
                priority = task.priority,
                autoReschedule = task.autoReschedule,
                repeatRule = task.repeat.takeIf { task.dueDate != null },
                repeatDay = task.dueDate?.dayOfMonth.takeIf { task.repeat != null },
                createdAt = now,
                updatedAt = now,
            ),
            subtaskTitles = task.subtasks.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }

    override suspend fun getTask(id: Long): Task? = taskDao.getWithSubtasks(id)?.toDomain()

    override fun observeTask(id: Long): Flow<Task?> = taskDao.observeWithSubtasks(id).map { it?.toDomain() }

    override suspend fun updateTask(id: Long, edit: TaskEdit) {
        val before = taskDao.getWithSubtasks(id)?.task ?: return
        val repeat = edit.repeat.takeIf { edit.dueDate != null }
        // El día del mes se fija al elegir la fecha; editar otra cosa en febrero no debe cambiar el 31.
        val sameSeries = before.repeatRule == repeat && before.dueDate == edit.dueDate
        taskDao.updateFields(
            id = id,
            title = edit.title.trim(),
            notes = edit.notes?.trim()?.takeIf { it.isNotEmpty() },
            dueDate = edit.dueDate,
            priority = edit.priority,
            autoReschedule = edit.autoReschedule,
            repeatRule = repeat,
            repeatDay = if (repeat == null) null else before.repeatDay.takeIf { sameSeries } ?: edit.dueDate?.dayOfMonth,
            now = time.now(),
        )
    }

    override suspend fun addSubtask(taskId: Long, title: String) = taskDao.addSubtask(taskId, title)

    override suspend fun deleteSubtask(id: Long) = taskDao.deleteSubtask(id)

    override suspend fun complete(id: Long): Long? = taskDao.completeAndRepeat(id, time.now(), time.today())

    override suspend fun reopen(id: Long): Long? = taskDao.reopen(id, time.now())

    override suspend fun setSubtaskCompleted(id: Long, completed: Boolean) =
        taskDao.setSubtaskCompleted(id, completed)

    override suspend fun reschedule(id: Long, newDate: LocalDate) =
        taskDao.reschedule(id, newDate, time.now())

    override suspend fun rollOverOverdue(today: LocalDate): Int =
        taskDao.rollOverOverdue(today, time.now())

    /** Última tarea borrada, por si se pulsa "Deshacer". Solo en memoria. */
    @Volatile private var lastDeleted: TaskWithSubtasks? = null

    override suspend fun deleteTask(id: Long) {
        lastDeleted = taskDao.getWithSubtasks(id)
        taskDao.deleteTask(id)
    }

    override suspend fun restoreDeletedTask(id: Long): Boolean {
        val item = lastDeleted?.takeIf { it.task.id == id } ?: return false
        lastDeleted = null
        taskDao.restore(item)
        return true
    }
}
