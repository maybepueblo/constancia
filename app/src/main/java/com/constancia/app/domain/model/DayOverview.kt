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
    /** Unidades o minutos de ese día (COUNT y TIME). */
    val amount: Int = 0,
    /** Racha actual del hábito en días (en los que hay que evitar, días limpios). */
    val streakDays: Int = 0,
) {
    val isAvoid: Boolean get() = habit.kind == HabitKind.AVOID
    val isDone: Boolean get() = !isAvoid && status == LogStatus.DONE
    val isJustified: Boolean get() = status == LogStatus.SKIPPED
    val isRelapsed: Boolean get() = isAvoid && status == LogStatus.RELAPSED

    /** 0..1 hacia el objetivo del día. */
    val amountProgress: Float
        get() = when {
            isDone -> 1f
            !habit.hasAmount -> 0f
            else -> (amount.toFloat() / habit.targetOrOne).coerceIn(0f, 1f)
        }

    /**
     * ¿Cuenta para el progreso del día?
     * - Un día justificado no cuenta, ni un hábito a evitar (no hay nada que hacer).
     * - Un hábito semanal con el objetivo ya cubierto solo cuenta si se ha hecho hoy
     *   (así los días de descanso no dejan la barra por debajo del 100 %).
     */
    val countsTowardsDay: Boolean
        get() = !isAvoid && !isJustified && (weekProgress == null || isDone || !weekProgress.isMet)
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

    /** Rutinas en orden; vacío si ningún hábito tiene momento del día (lista única, sin cabeceras). */
    val routines: List<Pair<DayPart, List<HabitDayItem>>> =
        if (habits.all { it.habit.dayPart == DayPart.ANY }) {
            emptyList()
        } else {
            DayPart.entries.mapNotNull { part ->
                habits.filter { it.habit.dayPart == part }.takeIf { it.isNotEmpty() }?.let { part to it }
            }
        }
}
