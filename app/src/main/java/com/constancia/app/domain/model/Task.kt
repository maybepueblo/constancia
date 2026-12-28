package com.constancia.app.domain.model

import java.time.Instant
import java.time.LocalDate

data class Task(
    val id: Long,
    val title: String,
    val notes: String?,
    val dueDate: LocalDate?,
    val priority: TaskPriority,
    val completed: Boolean,
    val completedAt: Instant?,
    val autoReschedule: Boolean,
    val rescheduleCount: Int,
    val subtasks: List<Subtask>,
    val repeat: RepeatRule? = null,
) {
    val completedSubtasks: Int get() = subtasks.count { it.completed }
}

data class Subtask(
    val id: Long,
    val taskId: Long,
    val title: String,
    val completed: Boolean,
    val position: Int,
)

/** Datos de alta de una tarea (alta rápida). */
data class NewTask(
    val title: String,
    val dueDate: LocalDate?,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val subtasks: List<String> = emptyList(),
    val autoReschedule: Boolean = true,
    val repeat: RepeatRule? = null,
)

/** Campos editables de una tarea existente. */
data class TaskEdit(
    val title: String,
    val notes: String?,
    val dueDate: LocalDate?,
    val priority: TaskPriority,
    val autoReschedule: Boolean,
    val repeat: RepeatRule? = null,
)

data class TaskLists(
    val today: LocalDate,
    val todayAndOverdue: List<Task>,
    val upcoming: List<Task>,
    val undated: List<Task>,
)
