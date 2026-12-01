package com.constancia.app.domain.model

import java.time.LocalDate

data class WeekProgress(val done: Int, val target: Int) {
    val isMet: Boolean get() = done >= target
}

data class HabitDayItem(
    val habit: Habit,
    val status: LogStatus?,
    val note: String?,
    /** Solo para hábitos TIMES_PER_WEEK. */
    val weekProgress: WeekProgress?,
) {
    val isDone: Boolean get() = status == LogStatus.DONE
    val isJustified: Boolean get() = status == LogStatus.SKIPPED

    /**
     * ¿Cuenta para el progreso del día?
     * - Un día justificado no cuenta.
     * - Un hábito semanal con el objetivo ya cubierto solo cuenta si se ha hecho hoy
     *   (así los días de descanso no dejan la barra por debajo del 100 %).
     */
    val countsTowardsDay: Boolean
        get() = !isJustified && (weekProgress == null || isDone || !weekProgress.isMet)
}

data class DayOverview(
    val date: LocalDate,
    val isToday: Boolean,
    val isFuture: Boolean,
    val habits: List<HabitDayItem>,
    val tasks: List<Task>,
) {
    val totalCount: Int = habits.count { it.countsTowardsDay } + tasks.size
    val completedCount: Int = habits.count { it.countsTowardsDay && it.isDone } + tasks.count { it.completed }
    val progress: Float = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
    val isEmpty: Boolean get() = habits.isEmpty() && tasks.isEmpty()
}
