package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.ScheduleSegment
import java.time.LocalDate

/** Tramo con la misma frecuencia. [end] = null si sigue vigente. [frequency] = null si está en pausa. */
data class TimelineSpan(val start: LocalDate, val end: LocalDate?, val frequency: HabitFrequency?)

/**
 * Qué frecuencia tenía un hábito cada día. Sin historial de cambios, la actual vale para todo el
 * pasado. Con historial, cada día se juzga con la regla que estaba vigente ese día, así que cambiar
 * la frecuencia (o archivar y restaurar) no reescribe las rachas anteriores.
 */
class HabitTimeline(private val habit: Habit, schedule: List<ScheduleSegment>) {

    private val changes: List<ScheduleSegment> = schedule.sortedBy { it.from }

    val spans: List<TimelineSpan> = buildSpans()

    /** null si el hábito estaba en pausa (archivado) ese día. */
    fun frequencyAt(date: LocalDate): HabitFrequency? =
        if (changes.isEmpty()) {
            habit.frequency
        } else {
            (changes.lastOrNull { !it.from.isAfter(date) } ?: changes.first()).frequency
        }

    fun isScheduledOn(date: LocalDate): Boolean =
        !date.isBefore(habit.startDate) && frequencyAt(date)?.isScheduledOn(date.dayOfWeek) == true

    private fun buildSpans(): List<TimelineSpan> {
        val start = habit.startDate
        if (changes.isEmpty()) return listOf(TimelineSpan(start, null, habit.frequency))
        val points = listOf(ScheduleSegment(start, frequencyAt(start))) + changes.filter { it.from.isAfter(start) }
        // Tramos seguidos con la misma regla se unen (p. ej. cambiar y deshacer el cambio).
        val merged = points.fold(emptyList<ScheduleSegment>()) { acc, p ->
            if (acc.isNotEmpty() && acc.last().frequency == p.frequency) acc else acc + p
        }
        return merged.mapIndexed { i, p ->
            TimelineSpan(p.from, merged.getOrNull(i + 1)?.from?.minusDays(1), p.frequency)
        }
    }
}
