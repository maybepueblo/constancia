package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

/**
 * Recordatorio de un hábito O de una tarea (exactamente uno de los dos).
 * Se usan dos FK nulables en lugar de una columna polimórfica para conservar el borrado en
 * cascada y la integridad referencial. SQLite/Room no permiten CHECK, así que la regla
 * "exactamente un propietario" se garantiza en el init y en las factorías.
 *
 * El `id` se reutiliza como requestCode del PendingIntent de AlarmManager (Fase 3).
 */
@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["habit_id"]),
        Index(value = ["task_id"]),
        Index(value = ["enabled"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "habit_id")
    val habitId: Long? = null,

    @ColumnInfo(name = "task_id")
    val taskId: Long? = null,

    /** Hora local exacta del aviso. */
    val time: LocalTime,

    /**
     * Días activos (máscara). Para hábitos filtra qué días suena.
     * Para tareas se ignora: el aviso suena el día `due_date` de la tarea a esta hora.
     */
    @ColumnInfo(name = "days_of_week", defaultValue = "127")
    val daysOfWeek: Set<DayOfWeek> = DayOfWeek.entries.toSet(),

    @ColumnInfo(defaultValue = "1")
    val enabled: Boolean = true,

    /** Si el usuario pulsó "Posponer 1 hora": permite reprogramar el aviso tras un reinicio. */
    @ColumnInfo(name = "snoozed_until")
    val snoozedUntil: Instant? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Instant,
) {
    init {
        require((habitId == null) != (taskId == null)) {
            "Un recordatorio debe pertenecer exactamente a un hábito o a una tarea"
        }
    }

    companion object {
        fun forHabit(habitId: Long, time: LocalTime, days: Set<DayOfWeek>, now: Instant) =
            ReminderEntity(habitId = habitId, time = time, daysOfWeek = days, createdAt = now)

        fun forTask(taskId: Long, time: LocalTime, now: Instant) =
            ReminderEntity(taskId = taskId, time = time, createdAt = now)
    }
}
