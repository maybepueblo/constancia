package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * Motor de estadísticas: Kotlin puro, sin Android, determinista (recibe `today`).
 * Todo se deriva de los logs; nada se persiste salvo los hitos.
 *
 * Reglas acordadas:
 *  - Un día programado sin registro es fallo, EXCEPTO hoy (pendiente hasta que acabe el día).
 *  - Un día justificado (SKIPPED) es neutro: no rompe la racha, no suma días a la racha
 *    y no cuenta en el denominador de consistencia.
 *  - Hábitos "X veces por semana": la unidad es la semana (lunes-domingo). Una semana pasada
 *    incompleta rompe la racha; la semana en curso queda pendiente hasta el domingo.
 *  - La racha se expresa en días naturales (desde el primer cumplimiento de la racha hasta el
 *    último día evaluado), descontando los días justificados. Los hitos usan ese valor.
 */

enum class StreakUnit { OCCURRENCES, WEEKS }

data class StreakInfo(
    /** Racha actual en días naturales (sin contar días justificados). */
    val currentDays: Int,
    val bestDays: Int,
    /** Cumplimientos seguidos (diarios/días concretos) o semanas cumplidas seguidas (semanales). */
    val currentCount: Int,
    val bestCount: Int,
    val unit: StreakUnit,
    val currentStart: LocalDate?,
) {
    companion object {
        fun empty(unit: StreakUnit) = StreakInfo(0, 0, 0, 0, unit, null)
    }
}

/** Ratio de cumplimiento acumulable (para poder agregar varios hábitos). */
data class Ratio(val done: Double, val expected: Double) {
    val value: Float? get() = if (expected <= 0.0) null else (done / expected).coerceIn(0.0, 1.0).toFloat()
    operator fun plus(other: Ratio) = Ratio(done + other.done, expected + other.expected)

    companion object {
        val ZERO = Ratio(0.0, 0.0)
    }
}

data class Trajectory(
    val started: Boolean,
    /** Días transcurridos desde la fecha de inicio (0 = empieza hoy). */
    val totalDays: Long,
    val period: Period,
    val startDate: LocalDate,
)

data class HabitStats(
    val habit: Habit,
    val trajectory: Trajectory,
    val streak: StreakInfo,
    val weekRate: Float?,
    val monthRate: Float?,
    val overallRate: Float?,
    /** Puntuación de fuerza 0..100 (media móvil exponencial). */
    val strength: Int,
    val totalCompletions: Int,
    val nextMilestone: MilestoneType?,
    /** Progreso 0..1 hacia el siguiente hito. */
    val nextMilestoneProgress: Float,
)

object HabitStatsCalculator {

    /** Vida media de la puntuación de fuerza: en ocurrencias programadas y en semanas. */
    private const val HALF_LIFE_OCCURRENCES = 14.0
    private const val HALF_LIFE_WEEKS = 4.0

    fun compute(habit: Habit, logs: List<HabitLog>, today: LocalDate): HabitStats {
        val byDate = logs.associate { it.date to it.status }
        val streak = streak(habit, byDate, today)
        val weekStart = weekStart(today)
        val month = YearMonth.from(today)
        val next = MilestoneRules.next(streak.currentDays)
        val previousThreshold = MilestoneType.entries
            .lastOrNull { it.thresholdDays <= streak.currentDays }?.thresholdDays ?: 0
        return HabitStats(
            habit = habit,
            trajectory = trajectory(habit.startDate, today),
            streak = streak,
            weekRate = ratio(habit, byDate, weekStart, weekStart.plusDays(6), today).value,
            monthRate = ratio(habit, byDate, month.atDay(1), month.atEndOfMonth(), today).value,
            overallRate = ratio(habit, byDate, habit.startDate, today, today).value,
            strength = strength(habit, byDate, today),
            totalCompletions = logs.count { it.status == LogStatus.DONE && !it.date.isAfter(today) },
            nextMilestone = next,
            nextMilestoneProgress = next?.let {
                ((streak.currentDays - previousThreshold).toFloat() / (it.thresholdDays - previousThreshold))
                    .coerceIn(0f, 1f)
            } ?: 1f,
        )
    }

    // ---------------------------------------------------------------- Trayectoria

    fun trajectory(startDate: LocalDate, today: LocalDate): Trajectory {
        val started = !startDate.isAfter(today)
        return Trajectory(
            started = started,
            totalDays = if (started) ChronoUnit.DAYS.between(startDate, today) else 0,
            period = if (started) Period.between(startDate, today) else Period.ZERO,
            startDate = startDate,
        )
    }

    // ---------------------------------------------------------------- Rachas

    fun streak(habit: Habit, byDate: Map<LocalDate, LogStatus>, today: LocalDate): StreakInfo =
        when (val f = habit.frequency) {
            is HabitFrequency.TimesPerWeek -> weeklyStreak(habit.startDate, f.times, byDate, today)
            else -> dayBasedStreak(habit.startDate, habit.frequency, byDate, today)
        }

    private fun dayBasedStreak(
        start: LocalDate,
        frequency: HabitFrequency,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
    ): StreakInfo {
        if (start.isAfter(today)) return StreakInfo.empty(StreakUnit.OCCURRENCES)

        var runStart: LocalDate? = null
        var runCount = 0
        var runSkipped = 0
        var bestDays = 0
        var bestCount = 0

        var d = start
        while (!d.isAfter(today)) {
            val status = byDate[d]
            val scheduled = frequency.isScheduledOn(d.dayOfWeek)
            when {
                status == LogStatus.DONE -> {
                    if (runStart == null) runStart = d
                    runCount++
                }
                status == LogStatus.SKIPPED -> if (runStart != null) runSkipped++
                scheduled && d != today -> {
                    // Fallo: se cierra la racha el día anterior.
                    if (runStart != null) {
                        val days = spanDays(runStart, d.minusDays(1)) - runSkipped
                        bestDays = maxOf(bestDays, days)
                        bestCount = maxOf(bestCount, runCount)
                    }
                    runStart = null
                    runCount = 0
                    runSkipped = 0
                }
                else -> Unit // día no programado u hoy pendiente: neutro
            }
            d = d.plusDays(1)
        }

        val currentStart = runStart
        val currentDays = if (currentStart != null) {
            val todayPending = frequency.isScheduledOn(today.dayOfWeek) && byDate[today] == null
            val end = if (todayPending) today.minusDays(1) else today
            (spanDays(currentStart, end) - runSkipped).coerceAtLeast(0)
        } else {
            0
        }
        return StreakInfo(
            currentDays = currentDays,
            bestDays = maxOf(bestDays, currentDays),
            currentCount = runCount,
            bestCount = maxOf(bestCount, runCount),
            unit = StreakUnit.OCCURRENCES,
            currentStart = currentStart,
        )
    }

    private fun weeklyStreak(
        start: LocalDate,
        target: Int,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
    ): StreakInfo {
        if (start.isAfter(today)) return StreakInfo.empty(StreakUnit.WEEKS)
        val currentWeek = weekStart(today)

        var runStart: LocalDate? = null
        var runWeeks = 0
        var runSkipped = 0
        var bestDays = 0
        var bestWeeks = 0

        var w = weekStart(start)
        while (!w.isAfter(currentWeek)) {
            val week = weekSummary(w, start, target, byDate, today)
            val isCurrent = w == currentWeek
            when {
                week.met -> {
                    if (runStart == null) runStart = maxOf(w, start)
                    runWeeks++
                    runSkipped += week.skipped
                }
                week.excused -> runSkipped += week.skipped // semana entera justificada: neutra
                isCurrent -> Unit // semana en curso pendiente
                else -> {
                    if (runStart != null) {
                        val days = spanDays(runStart, w.minusDays(1)) - runSkipped
                        bestDays = maxOf(bestDays, days)
                        bestWeeks = maxOf(bestWeeks, runWeeks)
                    }
                    runStart = null
                    runWeeks = 0
                    runSkipped = 0
                }
            }
            w = w.plusWeeks(1)
        }

        val currentStart = runStart
        val currentDays = if (currentStart != null) {
            val currentMet = weekSummary(currentWeek, start, target, byDate, today).met
            val end = if (currentMet) today else currentWeek.minusDays(1)
            if (end.isBefore(currentStart)) 0 else (spanDays(currentStart, end) - runSkipped).coerceAtLeast(0)
        } else {
            0
        }
        return StreakInfo(
            currentDays = currentDays,
            bestDays = maxOf(bestDays, currentDays),
            currentCount = runWeeks,
            bestCount = maxOf(bestWeeks, runWeeks),
            unit = StreakUnit.WEEKS,
            currentStart = currentStart,
        )
    }

    private data class WeekSummary(val done: Int, val skipped: Int, val required: Int) {
        val met: Boolean get() = required > 0 && done >= required || required == 0 && done > 0
        val excused: Boolean get() = required == 0 && done == 0
    }

    /**
     * Objetivo de la semana: min(objetivo, días disponibles desde la fecha de inicio) menos los
     * días justificados. Así una primera semana parcial no exige el objetivo completo.
     */
    private fun weekSummary(
        weekStart: LocalDate,
        habitStart: LocalDate,
        target: Int,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
    ): WeekSummary {
        val weekEnd = weekStart.plusDays(6)
        val from = maxOf(weekStart, habitStart)
        var done = 0
        var skipped = 0
        var d = from
        while (!d.isAfter(minOf(weekEnd, today))) {
            when (byDate[d]) {
                LogStatus.DONE -> done++
                LogStatus.SKIPPED -> skipped++
                null -> Unit
            }
            d = d.plusDays(1)
        }
        val available = spanDays(from, weekEnd)
        val required = (min(target, available) - skipped).coerceAtLeast(0)
        return WeekSummary(done, skipped, required)
    }

    // ---------------------------------------------------------------- Consistencia

    /**
     * Cumplimiento en [from, to] (recortado a [inicio del hábito, hoy]).
     * Diarios/días concretos: cumplidos / programados (sin justificados ni hoy pendiente).
     * Semanales: por semana, min(hechos, requerido) / requerido; la semana en curso se prorratea
     * por los días transcurridos para no penalizar a mitad de semana.
     */
    fun ratio(
        habit: Habit,
        byDate: Map<LocalDate, LogStatus>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
    ): Ratio {
        val start = maxOf(from, habit.startDate)
        val end = minOf(to, today)
        if (start.isAfter(end)) return Ratio.ZERO

        val frequency = habit.frequency
        if (frequency is HabitFrequency.TimesPerWeek) {
            return weeklyRatio(habit.startDate, frequency.times, byDate, start, end, today)
        }

        var done = 0.0
        var expected = 0.0
        var d = start
        while (!d.isAfter(end)) {
            if (frequency.isScheduledOn(d.dayOfWeek)) {
                when (byDate[d]) {
                    LogStatus.DONE -> {
                        done++
                        expected++
                    }
                    LogStatus.SKIPPED -> Unit
                    null -> if (d != today) expected++
                }
            }
            d = d.plusDays(1)
        }
        return Ratio(done, expected)
    }

    private fun weeklyRatio(
        habitStart: LocalDate,
        target: Int,
        byDate: Map<LocalDate, LogStatus>,
        start: LocalDate,
        end: LocalDate,
        today: LocalDate,
    ): Ratio {
        var done = 0.0
        var expected = 0.0
        val currentWeek = weekStart(today)
        var w = weekStart(start)
        while (!w.isAfter(end)) {
            val weekEnd = w.plusDays(6)
            // Cada semana se imputa al periodo que contiene su domingo (o es la semana en curso).
            val belongs = (!weekEnd.isBefore(start) && !weekEnd.isAfter(end)) || w == currentWeek
            if (belongs) {
                val s = weekSummary(w, habitStart, target, byDate, today)
                if (s.required > 0) {
                    if (w == currentWeek && !s.met) {
                        val from = maxOf(w, habitStart)
                        val elapsed = spanDays(from, today).toDouble()
                        val available = spanDays(from, weekEnd).toDouble()
                        val expectedSoFar = s.required * elapsed / available
                        expected += maxOf(expectedSoFar, s.done.toDouble())
                        done += s.done
                    } else {
                        expected += s.required
                        done += min(s.done, s.required)
                    }
                }
            }
            w = w.plusWeeks(1)
        }
        return Ratio(done, expected)
    }

    // ---------------------------------------------------------------- Fuerza

    /**
     * Media móvil exponencial sobre las ocurrencias evaluables: un fallo aislado la baja poco,
     * la constancia la sube de forma sostenida. 0..100.
     */
    fun strength(habit: Habit, byDate: Map<LocalDate, LogStatus>, today: LocalDate): Int {
        if (habit.startDate.isAfter(today)) return 0
        var score = 0.0
        val frequency = habit.frequency
        if (frequency is HabitFrequency.TimesPerWeek) {
            val alpha = 1 - 0.5.pow(1 / HALF_LIFE_WEEKS)
            val currentWeek = weekStart(today)
            var w = weekStart(habit.startDate)
            while (!w.isAfter(currentWeek)) {
                val s = weekSummary(w, habit.startDate, frequency.times, byDate, today)
                val evaluable = w != currentWeek || s.met
                if (evaluable && s.required > 0) {
                    val value = min(1.0, s.done.toDouble() / s.required)
                    score += alpha * (value - score)
                }
                w = w.plusWeeks(1)
            }
        } else {
            val alpha = 1 - 0.5.pow(1 / HALF_LIFE_OCCURRENCES)
            var d = habit.startDate
            while (!d.isAfter(today)) {
                if (frequency.isScheduledOn(d.dayOfWeek)) {
                    when (byDate[d]) {
                        LogStatus.DONE -> score += alpha * (1 - score)
                        LogStatus.SKIPPED -> Unit
                        null -> if (d != today) score += alpha * (0 - score)
                    }
                }
                d = d.plusDays(1)
            }
        }
        return (score * 100).roundToInt().coerceIn(0, 100)
    }

    // ---------------------------------------------------------------- Utilidades

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Días entre dos fechas, ambas incluidas. */
    private fun spanDays(from: LocalDate, to: LocalDate): Int = (ChronoUnit.DAYS.between(from, to) + 1).toInt()
}

object MilestoneRules {
    fun reached(currentStreakDays: Int): List<MilestoneType> =
        MilestoneType.entries.filter { currentStreakDays >= it.thresholdDays }

    fun next(currentStreakDays: Int): MilestoneType? =
        MilestoneType.entries.firstOrNull { currentStreakDays < it.thresholdDays }
}
