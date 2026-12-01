package com.constancia.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

data class Reminder(
    val id: Long = 0,
    val habitId: Long? = null,
    val taskId: Long? = null,
    val time: LocalTime,
    /** Días activos (hábitos). En tareas se ignora: suena el día de la fecha asignada. */
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val enabled: Boolean = true,
    val snoozedUntil: Instant? = null,
)

/** Recordatorio en edición (sin id ni propietario). */
data class ReminderDraft(
    val time: LocalTime,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
)

/**
 * Cálculo puro de la siguiente vez que debe sonar un recordatorio.
 * - Hábito: siguiente día >= hoy que esté entre los días activos del recordatorio, sea día
 *   programado del hábito y no anterior a su fecha de inicio. Archivado = nunca.
 * - Tarea: el día de su fecha a la hora indicada, si es futuro y la tarea sigue pendiente.
 * - Si hay un "Posponer" vigente, se devuelve el más próximo de los dos.
 */
object NextTrigger {

    private const val SEARCH_DAYS = 8L

    fun forHabit(reminder: Reminder, habit: Habit, now: ZonedDateTime): ZonedDateTime? {
        if (!reminder.enabled || habit.archived) return null
        val zone = now.zone
        var regular: ZonedDateTime? = null
        val firstDay = maxOf(now.toLocalDate(), habit.startDate)
        for (offset in 0 until SEARCH_DAYS) {
            val date = firstDay.plusDays(offset)
            val day = date.dayOfWeek
            if (day !in reminder.days || !habit.frequency.isScheduledOn(day)) continue
            val candidate = date.atTime(reminder.time).atZone(zone)
            if (candidate.isAfter(now)) {
                regular = candidate
                break
            }
        }
        return earliest(regular, snooze(reminder, now))
    }

    fun forTask(reminder: Reminder, task: Task, now: ZonedDateTime): ZonedDateTime? {
        if (!reminder.enabled || task.completed) return null
        val due = task.dueDate ?: return snooze(reminder, now)
        val candidate = due.atTime(reminder.time).atZone(now.zone).takeIf { it.isAfter(now) }
        return earliest(candidate, snooze(reminder, now))
    }

    private fun snooze(reminder: Reminder, now: ZonedDateTime): ZonedDateTime? =
        reminder.snoozedUntil?.takeIf { it.isAfter(now.toInstant()) }?.atZone(now.zone)

    private fun earliest(a: ZonedDateTime?, b: ZonedDateTime?): ZonedDateTime? = when {
        a == null -> b
        b == null -> a
        else -> if (a.isBefore(b)) a else b
    }
}
