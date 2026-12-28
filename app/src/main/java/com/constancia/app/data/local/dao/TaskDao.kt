package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.RepeatSchedule
import com.constancia.app.domain.model.TaskPriority
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
abstract class TaskDao {

    @Insert
    abstract suspend fun insertTask(task: TaskEntity): Long

    @Update
    abstract suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    abstract suspend fun deleteTask(id: Long)

    @Insert
    abstract suspend fun insertSubtasks(subtasks: List<SubtaskEntity>): List<Long>

    @Update
    abstract suspend fun updateSubtask(subtask: SubtaskEntity)

    @Query("DELETE FROM subtasks WHERE id = :id")
    abstract suspend fun deleteSubtask(id: Long)

    @Query("UPDATE subtasks SET completed = :completed WHERE id = :id")
    abstract suspend fun setSubtaskCompleted(id: Long, completed: Boolean)

    /** Creación rápida con subtareas en una sola transacción. */
    @Transaction
    open suspend fun insertWithSubtasks(task: TaskEntity, subtaskTitles: List<String>): Long {
        val taskId = insertTask(task)
        if (subtaskTitles.isNotEmpty()) {
            insertSubtasks(
                subtaskTitles.mapIndexed { index, title ->
                    SubtaskEntity(taskId = taskId, title = title, position = index)
                },
            )
        }
        return taskId
    }

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract fun observeWithSubtasks(id: Long): Flow<TaskWithSubtasks?>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract suspend fun getWithSubtasks(id: Long): TaskWithSubtasks?

    @Query(
        """
        UPDATE tasks
        SET title = :title, notes = :notes, due_date = :dueDate, priority = :priority,
            auto_reschedule = :autoReschedule, repeat_rule = :repeatRule, repeat_day = :repeatDay,
            original_due_date = CASE WHEN due_date IS :dueDate THEN original_due_date ELSE NULL END,
            updated_at = :now
        WHERE id = :id
        """,
    )
    abstract suspend fun updateFields(
        id: Long,
        title: String,
        notes: String?,
        dueDate: LocalDate?,
        priority: TaskPriority,
        autoReschedule: Boolean,
        repeatRule: RepeatRule?,
        repeatDay: Int?,
        now: Instant,
    )

    @Query("UPDATE tasks SET next_task_id = :nextId WHERE id = :id")
    abstract suspend fun setNextTask(id: Long, nextId: Long?)

    /**
     * Completa la tarea y, si se repite, crea la siguiente con las subtareas sin marcar.
     * Devuelve el id de la nueva; null si no había que crearla (o ya existe).
     */
    @Transaction
    open suspend fun completeAndRepeat(id: Long, now: Instant, today: LocalDate): Long? {
        val item = getWithSubtasks(id) ?: return null
        if (item.task.completed) return null
        setCompleted(id, true, now, now)
        val task = item.task
        val rule = task.repeatRule ?: return null
        val base = task.originalDueDate ?: task.dueDate ?: today
        if (task.nextTaskId?.let { getWithSubtasks(it) } != null) return null
        val nextId = insertWithSubtasks(
            task.copy(
                id = 0,
                dueDate = RepeatSchedule.next(rule, base, today, task.repeatDay ?: base.dayOfMonth),
                completed = false,
                completedAt = null,
                originalDueDate = null,
                rescheduleCount = 0,
                nextTaskId = null,
                createdAt = now,
                updatedAt = now,
            ),
            item.subtasks.sortedBy { it.position }.map { it.title },
        )
        setNextTask(id, nextId)
        return nextId
    }

    /** Reabre la tarea. Devuelve el id de la repetición que creó si se ha retirado (nadie la tocó). */
    @Transaction
    open suspend fun reopen(id: Long, now: Instant): Long? {
        val task = getWithSubtasks(id)?.task ?: return null
        setCompleted(id, false, null, now)
        val next = task.nextTaskId?.let { getWithSubtasks(it) } ?: return null
        val untouched = !next.task.completed && next.task.updatedAt == next.task.createdAt &&
            next.subtasks.none { it.completed }
        if (!untouched) return null
        deleteTask(next.task.id)
        setNextTask(id, null)
        return next.task.id
    }

    /** Vuelve a crear una tarea borrada con sus mismos ids. */
    @Transaction
    open suspend fun restore(item: TaskWithSubtasks) {
        insertTask(item.task)
        if (item.subtasks.isNotEmpty()) insertSubtasks(item.subtasks)
    }

    @Query("SELECT COALESCE(MAX(position), -1) FROM subtasks WHERE task_id = :taskId")
    abstract suspend fun maxSubtaskPosition(taskId: Long): Int

    @Transaction
    open suspend fun addSubtask(taskId: Long, title: String) {
        insertSubtasks(listOf(SubtaskEntity(taskId = taskId, title = title, position = maxSubtaskPosition(taskId) + 1)))
    }

    /**
     * Tareas de la pantalla Hoy:
     *  - pendientes con fecha <= hoy (incluye vencidas aún no reprogramadas), y
     *  - completadas hoy (para mostrarlas tachadas y alimentar la barra de progreso).
     * [dayStart, dayEnd) son los instantes de inicio/fin del día en la zona del usuario.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM tasks
        WHERE (completed = 0 AND due_date IS NOT NULL AND due_date <= :date)
           OR (completed = 1 AND completed_at >= :dayStart AND completed_at < :dayEnd)
        ORDER BY completed, priority DESC, due_date, sort_order, created_at
        """,
    )
    abstract fun observeForToday(date: LocalDate, dayStart: Instant, dayEnd: Instant): Flow<List<TaskWithSubtasks>>

    /** Tareas de un día concreto (navegación por fechas). */
    @Transaction
    @Query("SELECT * FROM tasks WHERE due_date = :date ORDER BY completed, priority DESC, sort_order, created_at")
    abstract fun observeForDate(date: LocalDate): Flow<List<TaskWithSubtasks>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE completed = 0 AND due_date IS NULL ORDER BY priority DESC, created_at")
    abstract fun observeUndated(): Flow<List<TaskWithSubtasks>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE completed = 0 AND due_date > :date ORDER BY due_date, priority DESC")
    abstract fun observeUpcoming(date: LocalDate): Flow<List<TaskWithSubtasks>>

    @Query("UPDATE tasks SET completed = :completed, completed_at = :completedAt, updated_at = :updatedAt WHERE id = :id")
    abstract suspend fun setCompleted(id: Long, completed: Boolean, completedAt: Instant?, updatedAt: Instant)

    /** Reprogramación manual en un toque ("Mañana"). Conserva la fecha original la primera vez. */
    @Query(
        """
        UPDATE tasks
        SET original_due_date = COALESCE(original_due_date, due_date),
            due_date = :newDate,
            reschedule_count = reschedule_count + 1,
            updated_at = :now
        WHERE id = :id
        """,
    )
    abstract suspend fun reschedule(id: Long, newDate: LocalDate, now: Instant)

    /**
     * Rollover automático: mueve a hoy las tareas vencidas, pendientes y con auto_reschedule.
     * Lo ejecuta un Worker diario (Fase 3) y también la app al abrirse (Fase 1). Idempotente.
     */
    @Query(
        """
        UPDATE tasks
        SET original_due_date = COALESCE(original_due_date, due_date),
            due_date = :today,
            reschedule_count = reschedule_count + 1,
            updated_at = :now
        WHERE completed = 0 AND auto_reschedule = 1 AND due_date < :today
        """,
    )
    abstract suspend fun rollOverOverdue(today: LocalDate, now: Instant): Int
}
