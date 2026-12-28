package com.constancia.app.data

import com.constancia.app.data.local.dao.HabitLogDao
import com.constancia.app.data.local.dao.TaskDao
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.domain.model.JournalEntry
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Las operaciones sueltas en memoria; las transacciones que se prueban son las reales del DAO. */
class FakeLogDao : HabitLogDao() {
    val rows = mutableMapOf<Pair<Long, LocalDate>, HabitLogEntity>()

    override suspend fun upsert(log: HabitLogEntity): Long {
        rows[log.habitId to log.date] = log
        return 1
    }
    override suspend fun get(habitId: Long, date: LocalDate) = rows[habitId to date]
    override suspend fun delete(habitId: Long, date: LocalDate) = if (rows.remove(habitId to date) == null) 0 else 1
    override suspend fun updateNote(habitId: Long, date: LocalDate, note: String?) = change(habitId, date) { it.copy(note = note) }
    override suspend fun updateStatus(habitId: Long, date: LocalDate, status: LogStatus, now: Instant) =
        change(habitId, date) { it.copy(status = status, loggedAt = now) }
    override suspend fun countSkippedInRange(habitId: Long, from: LocalDate, to: LocalDate): Int = error("no usado")
    override fun observeNotes(): Flow<List<JournalEntry>> = error("no usado")

    private fun change(habitId: Long, date: LocalDate, block: (HabitLogEntity) -> HabitLogEntity): Int {
        val row = rows[habitId to date] ?: return 0
        rows[habitId to date] = block(row)
        return 1
    }
}

class FakeTaskDao : TaskDao() {
    val tasks = sortedMapOf<Long, TaskEntity>()
    val subtasks = sortedMapOf<Long, SubtaskEntity>()
    private var nextId = 1L

    override suspend fun insertTask(task: TaskEntity): Long {
        val id = if (task.id == 0L) nextId++ else task.id
        tasks[id] = task.copy(id = id)
        return id
    }
    override suspend fun updateTask(task: TaskEntity) {
        tasks[task.id] = task
    }
    override suspend fun deleteTask(id: Long) {
        tasks.remove(id)
        subtasks.values.removeIf { it.taskId == id }
    }
    override suspend fun insertSubtasks(subtasks: List<SubtaskEntity>): List<Long> = subtasks.map {
        val id = nextId++
        this.subtasks[id] = it.copy(id = id)
        id
    }
    override suspend fun updateSubtask(subtask: SubtaskEntity) {
        subtasks[subtask.id] = subtask
    }
    override suspend fun deleteSubtask(id: Long) {
        subtasks.remove(id)
    }
    override suspend fun setSubtaskCompleted(id: Long, completed: Boolean) {
        subtasks[id] = subtasks.getValue(id).copy(completed = completed)
    }
    override suspend fun getWithSubtasks(id: Long): TaskWithSubtasks? =
        tasks[id]?.let { TaskWithSubtasks(it, subtasks.values.filter { s -> s.taskId == id }) }
    override suspend fun updateFields(
        id: Long, title: String, notes: String?, dueDate: LocalDate?, priority: TaskPriority, autoReschedule: Boolean,
        repeatRule: RepeatRule?, repeatDay: Int?, now: Instant,
    ) {
        val t = tasks.getValue(id)
        tasks[id] = t.copy(
            title = title, notes = notes, dueDate = dueDate, priority = priority, autoReschedule = autoReschedule,
            repeatRule = repeatRule, repeatDay = repeatDay, updatedAt = now,
            originalDueDate = t.originalDueDate.takeIf { t.dueDate == dueDate },
        )
    }
    override suspend fun setNextTask(id: Long, nextId: Long?) {
        tasks[id] = tasks.getValue(id).copy(nextTaskId = nextId)
    }
    override suspend fun setCompleted(id: Long, completed: Boolean, completedAt: Instant?, updatedAt: Instant) {
        tasks[id] = tasks.getValue(id).copy(completed = completed, completedAt = completedAt, updatedAt = updatedAt)
    }
    override suspend fun reschedule(id: Long, newDate: LocalDate, now: Instant) {
        val t = tasks.getValue(id)
        tasks[id] = t.copy(
            originalDueDate = t.originalDueDate ?: t.dueDate, dueDate = newDate,
            rescheduleCount = t.rescheduleCount + 1, updatedAt = now,
        )
    }
    override suspend fun maxSubtaskPosition(taskId: Long): Int = error("no usado")
    override suspend fun rollOverOverdue(today: LocalDate, now: Instant): Int = error("no usado")
    override fun observeWithSubtasks(id: Long): Flow<TaskWithSubtasks?> = error("no usado")
    override fun observeForToday(date: LocalDate, dayStart: Instant, dayEnd: Instant): Flow<List<TaskWithSubtasks>> = error("no usado")
    override fun observeForDate(date: LocalDate): Flow<List<TaskWithSubtasks>> = error("no usado")
    override fun observeUndated(): Flow<List<TaskWithSubtasks>> = error("no usado")
    override fun observeUpcoming(date: LocalDate): Flow<List<TaskWithSubtasks>> = error("no usado")
}
