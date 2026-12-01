package com.constancia.app.domain.stats

import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.LogStatus
import java.time.LocalDate

enum class DayState {
    /** Todo lo programado, cumplido (o justificado). Suma a la racha. */
    COMPLETE,

    /** Algo hecho pero no todo, en un día ya pasado: rompe la racha. */
    PARTIAL,

    /** Nada hecho en un día pasado con hábitos programados: rompe la racha. */
    MISSED,

    /** Hoy, aún sin completar: no rompe la racha todavía. */
    PENDING,

    /** Nada programado (descanso): neutro. */
    REST,

    FUTURE,
}

data class GlobalStreak(
    /** Días completos seguidos (estilo Duolingo: cada día completo suma 1). */
    val currentDays: Int,
    val bestDays: Int,
    val todayDone: Int,
    val todayRequired: Int,
    val todayState: DayState,
    /** Lunes..domingo de la semana actual. */
    val week: List<DayState>,
    val hasHabits: Boolean,
) {
    val todayRemaining: Int get() = (todayRequired - todayDone).coerceAtLeast(0)
}

/**
 * Racha global para el widget: un día cuenta si se cumplen todos los hábitos diarios o de días
 * concretos programados ese día (los justificados no se exigen). Los hábitos semanales no se
 * exigen por día, pero hacer uno convierte un día de descanso en día completo.
 */
object GlobalStreakCalculator {

    private const val MAX_LOOKBACK_DAYS = 3 * 366L

    fun compute(histories: List<HabitHistory>, today: LocalDate): GlobalStreak {
        val maps = histories.map { it to it.logs.associate { l -> l.date to l.status } }

        fun stateOf(date: LocalDate): Triple<DayState, Int, Int> {
            if (date.isAfter(today)) return Triple(DayState.FUTURE, 0, 0)
            var required = 0
            var done = 0
            var weeklyDone = false
            for ((history, byDate) in maps) {
                val habit = history.habit
                if (date.isBefore(habit.startDate)) continue
                val status = byDate[date]
                if (habit.frequency is HabitFrequency.TimesPerWeek) {
                    if (status == LogStatus.DONE) weeklyDone = true
                    continue
                }
                if (!habit.frequency.isScheduledOn(date.dayOfWeek) || status == LogStatus.SKIPPED) continue
                required++
                if (status == LogStatus.DONE) done++
            }
            val state = when {
                required == 0 -> if (weeklyDone) DayState.COMPLETE else DayState.REST
                done == required -> DayState.COMPLETE
                date == today -> DayState.PENDING
                done > 0 -> DayState.PARTIAL
                else -> DayState.MISSED
            }
            return Triple(state, done, required)
        }

        val earliest = histories.minOfOrNull { it.habit.startDate }
        val (todayState, todayDone, todayRequired) = stateOf(today)
        val weekStart = HabitStatsCalculator.weekStart(today)
        val week = (0L until 7L).map { stateOf(weekStart.plusDays(it)).first }

        if (earliest == null || earliest.isAfter(today)) {
            return GlobalStreak(0, 0, todayDone, todayRequired, todayState, week, histories.isNotEmpty())
        }

        // Racha actual: hacia atrás desde hoy.
        var current = 0
        var d = today
        val limit = maxOf(earliest, today.minusDays(MAX_LOOKBACK_DAYS))
        while (!d.isBefore(limit)) {
            when (stateOf(d).first) {
                DayState.COMPLETE -> current++
                DayState.PENDING, DayState.REST, DayState.FUTURE -> Unit
                DayState.PARTIAL, DayState.MISSED -> break
            }
            d = d.minusDays(1)
        }

        // Mejor racha: hacia delante.
        var best = 0
        var run = 0
        d = limit
        while (!d.isAfter(today)) {
            when (stateOf(d).first) {
                DayState.COMPLETE -> {
                    run++
                    best = maxOf(best, run)
                }
                DayState.PARTIAL, DayState.MISSED -> run = 0
                else -> Unit
            }
            d = d.plusDays(1)
        }

        return GlobalStreak(
            currentDays = current,
            bestDays = maxOf(best, current),
            todayDone = todayDone,
            todayRequired = todayRequired,
            todayState = todayState,
            week = week,
            hasHabits = true,
        )
    }
}
