package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["completed", "due_date"]),
        Index(value = ["completed_at"]),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val title: String,

    val notes: String? = null,

    /** Fecha asignada. Null = bandeja "sin fecha" (no aparece en Hoy). */
    @ColumnInfo(name = "due_date")
    val dueDate: LocalDate?,

    /** Persistida como Int (0..2) vía Converters. */
    @ColumnInfo(defaultValue = "1")
    val priority: TaskPriority = TaskPriority.MEDIUM,

    @ColumnInfo(defaultValue = "0")
    val completed: Boolean = false,

    @ColumnInfo(name = "completed_at")
    val completedAt: Instant? = null,

    /** Si es true, el rollover diario la mueve a hoy cuando vence sin completarse. */
    @ColumnInfo(name = "auto_reschedule", defaultValue = "1")
    val autoReschedule: Boolean = true,

    /** Primera fecha que tuvo antes de cualquier reprogramación (para mostrar "pospuesta N veces"). */
    @ColumnInfo(name = "original_due_date")
    val originalDueDate: LocalDate? = null,

    @ColumnInfo(name = "reschedule_count", defaultValue = "0")
    val rescheduleCount: Int = 0,

    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Instant,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Instant,

    /** Al completarla se crea la siguiente. null = no se repite. */
    @ColumnInfo(name = "repeat_rule")
    val repeatRule: RepeatRule? = null,

    /** Día del mes elegido al principio (para volver al 31 tras un mes corto). */
    @ColumnInfo(name = "repeat_day")
    val repeatDay: Int? = null,

    /** Tarea que generó al completarse; evita duplicarla si se desmarca y se vuelve a marcar. */
    @ColumnInfo(name = "next_task_id")
    val nextTaskId: Long? = null,
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["task_id", "position"])],
)
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "task_id")
    val taskId: Long,

    val title: String,

    @ColumnInfo(defaultValue = "0")
    val completed: Boolean = false,

    /** Orden dentro de la tarea (las @Relation de Room no garantizan orden: se ordena en el mapper). */
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
)
