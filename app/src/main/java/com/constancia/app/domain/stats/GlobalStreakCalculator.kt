package com.constancia.app.domain.stats

import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import java.time.LocalDate

enum class DayState {
    /** Todo lo de ese día, cumplido (o justificado). Suma a la racha. */
    COMPLETE,

    /** Algo hecho pero no todo, en un día ya cerrado: rompe la racha. */
    PARTIAL,

    /** Nada hecho en un día cerrado con hábitos programados: rompe la racha. */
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
    /** Si el día acabara así, ¿se perdería la racha? Falso cuando solo faltan semanales con margen. */
    val atRisk: Boolean = false,
) {
    val todayRemaining: Int get() = (todayRequired - todayDone).coerceAtLeast(0)
}

/**
 * Racha global (Inicio, Progreso y widget).
 *
 * Hoy está COMPLETE solo cuando no queda nada pendiente en Inicio: los hábitos que tocan hoy y los
 * semanales cuyo objetivo de la semana sigue abierto. Hacer uno de varios nunca basta.
 *
 * En los días pasados:
 *  - los diarios, los de días concretos y los que hay que evitar se exigen día a día;
 *  - los semanales se juzgan por semanas: una semana completa sin cumplir rompe la racha en su
 *    último día, y entre medias no exigen nada (hacer uno convierte un descanso en día completo).
 */
object GlobalStreakCalculator {

    private const val MAX_LOOKBACK_DAYS = 3 * 366L

    private class Prepared(history: HabitHistory, today: LocalDate) {
        val habit = history.habit
        val timeline = history.timeline()
        val byDate = history.statuses(today)
        val failedWeekEnds = HabitStatsCalculator.failedWeekEnds(habit, byDate, today, history.schedule)
        val thisWeek = HabitStatsCalculator.weekGoal(habit, byDate, today, today, history.schedule)
    }

    private class Today(val state: DayState, val done: Int, val required: Int, val atRisk: Boolean)

    fun compute(histories: List<HabitHistory>, today: LocalDate): GlobalStreak {
        val items = histories.map { Prepared(it, today) }
        val now = todayState(items, today)

        fun stateOf(date: LocalDate): DayState = when {
            date.isAfter(today) -> DayState.FUTURE
            date == today -> now.state
            else -> pastState(items, date)
        }

        val weekStart = HabitStatsCalculator.weekStart(today)
        val week = (0L until 7L).map { stateOf(weekStart.plusDays(it)) }
        val earliest = histories.minOfOrNull { it.habit.startDate }
        if (earliest == null || earliest.isAfter(today)) {
            return GlobalStreak(0, 0, now.done, now.required, now.state, week, histories.isNotEmpty())
        }

        // Un solo recorrido hacia delante: la racha abierta al final es la actual.
        var run = 0
        var best = 0
        var d = maxOf(earliest, today.minusDays(MAX_LOOKBACK_DAYS))
        while (!d.isAfter(today)) {
            when (stateOf(d)) {
                DayState.COMPLETE -> {
                    run++
                    best = maxOf(best, run)
                }
                DayState.PARTIAL, DayState.MISSED -> run = 0
                DayState.PENDING, DayState.REST, DayState.FUTURE -> Unit
            }
            d = d.plusDays(1)
        }

        return GlobalStreak(
            currentDays = run,
            bestDays = best,
            todayDone = now.done,
            todayRequired = now.required,
            todayState = now.state,
            week = week,
            hasHabits = true,
            atRisk = now.atRisk,
        )
    }

    /** Estado de los siete días de una semana cualquiera (lunes..domingo). */
    fun week(histories: List<HabitHistory>, weekStart: LocalDate, today: LocalDate): List<DayState> {
        val items = histories.map { Prepared(it, today) }
        return (0L until 7L).map { weekStart.plusDays(it) }.map { date ->
            when {
                date.isAfter(today) -> DayState.FUTURE
                date == today -> todayState(items, today).state
                else -> pastState(items, date)
            }
        }
    }

    private fun todayState(items: List<Prepared>, today: LocalDate): Today {
        var required = 0
        var done = 0
        var atRisk = false
        var relapsed = false
        for (item in items) {
            if (today.isBefore(item.habit.startDate)) continue
            val status = item.byDate[today]
            if (item.habit.kind == HabitKind.AVOID) {
                // No hay nada que hacer hoy: solo cuenta si ya ha habido recaída.
                if (status == LogStatus.RELAPSED) relapsed = true
                continue
            }
            if (status == LogStatus.SKIPPED) continue
            val frequency = item.timeline.frequencyAt(today) ?: continue // en pausa: no se exige
            val goal = item.thisWeek
            if (frequency is HabitFrequency.TimesPerWeek && goal != null) {
                when {
                    status == LogStatus.DONE -> {
                        required++
                        done++
                    }
                    !goal.isMet -> {
                        required++
                        if (goal.end == today) atRisk = true
                    }
                }
            } else if (frequency.isScheduledOn(today.dayOfWeek)) {
                required++
                if (status == LogStatus.DONE) done++ else atRisk = true
            }
        }
        val state = when {
            relapsed -> if (done > 0) DayState.PARTIAL else DayState.MISSED
            required == 0 -> DayState.REST
            done == required -> DayState.COMPLETE
            else -> DayState.PENDING
        }
        return Today(state, done, required, atRisk)
    }

    private fun pastState(items: List<Prepared>, date: LocalDate): DayState {
        var required = 0
        var done = 0
        var weeklyDone = false
        var weekFailed = false
        for (item in items) {
            if (date.isBefore(item.habit.startDate)) continue
            val status = item.byDate[date]
            if (date in item.failedWeekEnds) weekFailed = true
            val frequency = item.timeline.frequencyAt(date) ?: continue
            if (frequency is HabitFrequency.TimesPerWeek) {
                if (status == LogStatus.DONE) weeklyDone = true
                continue
            }
            if (!frequency.isScheduledOn(date.dayOfWeek) || status == LogStatus.SKIPPED) continue
            required++
            if (status == LogStatus.DONE) done++
        }
        return when {
            weekFailed || done < required -> if (done > 0 || weeklyDone) DayState.PARTIAL else DayState.MISSED
            required == 0 && !weeklyDone -> DayState.REST
            else -> DayState.COMPLETE
        }
    }
}
