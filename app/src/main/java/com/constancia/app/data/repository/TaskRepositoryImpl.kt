package com.constancia.app.data.repository

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.TaskDao
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.data.mapper.toDomain
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskPriority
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
                createdAt = now,
                updatedAt = now,
            ),
            subtaskTitles = task.subtasks.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }

    override suspend fun getTask(id: Long): Task? = taskDao.getWithSubtasks(id)?.toDomain()

    override fun observeTask(id: Long): Flow<Task?> = taskDao.observeWithSubtasks(id).map { it?.toDomain() }

    override suspend fun updateTask(id: Long, title: String, dueDate: LocalDate?, priority: TaskPriority) =
        taskDao.updateFields(id, title, dueDate, priority, time.now())

    override suspend fun addSubtask(taskId: Long, title: String) = taskDao.addSubtask(taskId, title)

    override suspend fun deleteSubtask(id: Long) = taskDao.deleteSubtask(id)

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        val now = time.now()
        taskDao.setCompleted(id = id, completed = completed, completedAt = if (completed) now else null, updatedAt = now)
    }

    override suspend fun setSubtaskCompleted(id: Long, completed: Boolean) =
        taskDao.setSubtaskCompleted(id, completed)

    override suspend fun reschedule(id: Long, newDate: LocalDate) =
        taskDao.reschedule(id, newDate, time.now())

    override suspend fun rollOverOverdue(today: LocalDate): Int =
        taskDao.rollOverOverdue(today, time.now())

    override suspend fun deleteTask(id: Long) = taskDao.deleteTask(id)
}
