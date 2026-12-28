package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.ScheduleSegment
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
 *  - Cada día se juzga con la frecuencia vigente ese día (ver HabitTimeline). Los días en pausa
 *    (hábito archivado) no cuentan como fallo en la constancia, pero cierran la racha.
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

/** Semana de un hábito "X veces por semana". [required] ya descuenta los días justificados. */
data class WeekGoal(val done: Int, val required: Int, val end: LocalDate) {
    val isMet: Boolean get() = done >= required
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

    fun compute(history: HabitHistory, today: LocalDate): HabitStats =
        compute(history.habit, history.logs, today, history.schedule)

    fun compute(
        habit: Habit,
        logs: List<HabitLog>,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): HabitStats {
        val byDate = effectiveStatuses(habit, logs, today, schedule)
        val streak = streak(habit, byDate, today, schedule)
        val weekStart = weekStart(today)
        val month = YearMonth.from(today)
        val next = MilestoneRules.next(streak.currentDays)
        val previousThreshold = MilestoneType.entries
            .lastOrNull { it.thresholdDays <= streak.currentDays }?.thresholdDays ?: 0
        return HabitStats(
            habit = habit,
            trajectory = trajectory(habit.startDate, today),
            streak = streak,
            weekRate = ratio(habit, byDate, weekStart, weekStart.plusDays(6), today, schedule).value,
            monthRate = ratio(habit, byDate, month.atDay(1), month.atEndOfMonth(), today, schedule).value,
            overallRate = ratio(habit, byDate, habit.startDate, today, today, schedule).value,
            strength = strength(habit, byDate, today, schedule),
            totalCompletions = byDate.count { it.value == LogStatus.DONE && !it.key.isAfter(today) },
            nextMilestone = next,
            nextMilestoneProgress = next?.let {
                ((streak.currentDays - previousThreshold).toFloat() / (it.thresholdDays - previousThreshold))
                    .coerceIn(0f, 1f)
            } ?: 1f,
        )
    }

    // ---------------------------------------------------------------- Registros

    /**
     * Estado de cada día tal como cuenta para las estadísticas:
     *  - A medias (PARTIAL) = no cumplido, así que desaparece.
     *  - A evitar: cada día pasado sin recaída es un día cumplido. Hoy queda pendiente hasta que
     *    acabe, salvo que ya haya recaída.
     * Todo cálculo debe partir de aquí, nunca de los registros en bruto.
     */
    fun effectiveStatuses(
        habit: Habit,
        logs: List<HabitLog>,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): Map<LocalDate, LogStatus> {
        if (habit.kind != HabitKind.AVOID) {
            val result = HashMap<LocalDate, LogStatus>(logs.size * 2)
            for (l in logs) {
                if (l.status == LogStatus.DONE || l.status == LogStatus.SKIPPED) result[l.date] = l.status
            }
            return result
        }
        val raw = logs.associate { it.date to it.status }
        val timeline = HabitTimeline(habit, schedule)
        val result = HashMap<LocalDate, LogStatus>()
        var d = habit.startDate
        while (!d.isAfter(today)) {
            val status = raw[d]
            when {
                status == LogStatus.RELAPSED || status == LogStatus.SKIPPED -> result[d] = status
                d == today || timeline.frequencyAt(d) == null -> Unit
                else -> result[d] = LogStatus.DONE
            }
            d = d.plusDays(1)
        }
        return result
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

    private fun unitOf(frequency: HabitFrequency) =
        if (frequency is HabitFrequency.TimesPerWeek) StreakUnit.WEEKS else StreakUnit.OCCURRENCES

    /** Racha abierta durante el recorrido. [end] es el último día confirmado (nunca "hoy pendiente"). */
    private class StreakRun {
        var start: LocalDate? = null
        var end: LocalDate? = null
        var skipped = 0
        var bestDays = 0
        val counts = mutableMapOf<StreakUnit, Int>()
        val bestCounts = mutableMapOf<StreakUnit, Int>()

        val days: Int
            get() {
                val s = start ?: return 0
                val e = end ?: return 0
                return if (e.isBefore(s)) 0 else (spanDays(s, e) - skipped).coerceAtLeast(0)
            }

        fun success(from: LocalDate, to: LocalDate, unit: StreakUnit, skippedDays: Int = 0) {
            if (start == null) start = from
            end = to
            skipped += skippedDays
            counts[unit] = (counts[unit] ?: 0) + 1
            bestCounts[unit] = maxOf(bestCounts[unit] ?: 0, counts.getValue(unit))
            bestDays = maxOf(bestDays, days)
        }

        /** Día o semana neutros: alargan la racha abierta sin sumar cumplimientos. */
        fun neutral(to: LocalDate, skippedDays: Int = 0) {
            if (start == null) return
            end = to
            skipped += skippedDays
            bestDays = maxOf(bestDays, days)
        }

        fun close() {
            start = null
            end = null
            skipped = 0
            counts.clear()
        }
    }

    fun streak(
        habit: Habit,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): StreakInfo {
        val unit = unitOf(habit.frequency)
        if (habit.startDate.isAfter(today)) return StreakInfo.empty(unit)
        val run = StreakRun()
        for (span in HabitTimeline(habit, schedule).spans) {
            if (span.start.isAfter(today)) break
            when (val f = span.frequency) {
                null -> run.close()
                is HabitFrequency.TimesPerWeek -> for (w in weeks(habit.startDate, span, f.times, byDate, today)) {
                    when {
                        w.met -> run.success(w.start, if (w.isCurrent) today else w.end, StreakUnit.WEEKS, w.skipped)
                        w.isCurrent -> Unit // semana en curso: pendiente hasta el domingo
                        w.excused -> run.neutral(w.end, w.skipped)
                        else -> run.close()
                    }
                }
                else -> {
                    var d = span.start
                    val last = minOf(span.end ?: today, today)
                    while (!d.isAfter(last)) {
                        val status = byDate[d]
                        when {
                            status == LogStatus.DONE -> run.success(d, d, StreakUnit.OCCURRENCES)
                            status == LogStatus.SKIPPED -> run.neutral(d, 1)
                            status == LogStatus.RELAPSED -> run.close()
                            !f.isScheduledOn(d.dayOfWeek) -> run.neutral(d)
                            d == today -> Unit // hoy pendiente
                            else -> run.close()
                        }
                        d = d.plusDays(1)
                    }
                }
            }
        }
        return StreakInfo(
            currentDays = run.days,
            bestDays = maxOf(run.bestDays, run.days),
            currentCount = run.counts[unit] ?: 0,
            bestCount = run.bestCounts[unit] ?: 0,
            unit = unit,
            currentStart = run.start,
        )
    }

    /** Semana (lunes-domingo) recortada al tramo en el que rigió el objetivo. */
    private data class WeekPiece(
        val start: LocalDate,
        val end: LocalDate,
        val done: Int,
        val skipped: Int,
        val required: Int,
        val isCurrent: Boolean,
    ) {
        val met: Boolean get() = done > 0 && done >= required
        val excused: Boolean get() = required == 0 && done == 0
    }

    /**
     * Semanas de un tramo "X veces por semana" hasta hoy. Objetivo de cada una, menos los días
     * justificados:
     *  - semana completa: el objetivo;
     *  - primera semana del hábito: min(objetivo, días disponibles);
     *  - semana partida por un cambio de frecuencia: la parte proporcional, redondeada hacia abajo.
     */
    private fun weeks(
        habitStart: LocalDate,
        span: TimelineSpan,
        target: Int,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
    ): List<WeekPiece> {
        val pieces = ArrayList<WeekPiece>()
        var monday = weekStart(span.start)
        while (!monday.isAfter(today)) {
            val start = maxOf(monday, span.start)
            val sunday = monday.plusDays(6)
            val end = if (span.end != null && span.end.isBefore(sunday)) span.end else sunday
            if (start.isAfter(end)) break
            var done = 0
            var skipped = 0
            var d = start
            while (!d.isAfter(minOf(end, today))) {
                when (byDate[d]) {
                    LogStatus.DONE -> done++
                    LogStatus.SKIPPED -> skipped++
                    else -> Unit
                }
                d = d.plusDays(1)
            }
            val available = spanDays(start, end)
            val goal = when {
                available == 7 -> target
                start == habitStart && end == sunday -> min(target, available)
                else -> target * available / 7
            }
            pieces += WeekPiece(start, end, done, skipped, (goal - skipped).coerceAtLeast(0), !today.isAfter(end))
            monday = monday.plusWeeks(1)
        }
        return pieces
    }

    /** Objetivo de la semana que contiene [date]; null si ese día el hábito no era semanal. */
    fun weekGoal(
        habit: Habit,
        byDate: Map<LocalDate, LogStatus>,
        date: LocalDate,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): WeekGoal? {
        val span = HabitTimeline(habit, schedule).spans
            .firstOrNull { !it.start.isAfter(date) && (it.end == null || !it.end.isBefore(date)) } ?: return null
        val f = span.frequency as? HabitFrequency.TimesPerWeek ?: return null
        return weeks(habit.startDate, span, f.times, byDate, maxOf(date, today))
            .firstOrNull { !it.start.isAfter(date) && !it.end.isBefore(date) }
            ?.let { WeekGoal(it.done, it.required, it.end) }
    }

    /**
     * Último día de cada semana completa que se quedó sin cumplir. Las semanas partidas (la del alta
     * o un cambio de frecuencia) no están aquí: crear un hábito un viernes no puede costar la racha.
     */
    fun failedWeekEnds(
        habit: Habit,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): Set<LocalDate> {
        val failed = HashSet<LocalDate>()
        for (span in HabitTimeline(habit, schedule).spans) {
            val f = span.frequency as? HabitFrequency.TimesPerWeek ?: continue
            weeks(habit.startDate, span, f.times, byDate, today)
                .filter { !it.isCurrent && !it.met && !it.excused && spanDays(it.start, it.end) == 7 }
                .mapTo(failed) { it.end }
        }
        return failed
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
        schedule: List<ScheduleSegment> = emptyList(),
    ): Ratio {
        val start = maxOf(from, habit.startDate)
        val end = minOf(to, today)
        if (start.isAfter(end)) return Ratio.ZERO

        var done = 0.0
        var expected = 0.0
        for (span in HabitTimeline(habit, schedule).spans) {
            when (val f = span.frequency) {
                null -> Unit
                is HabitFrequency.TimesPerWeek -> for (w in weeks(habit.startDate, span, f.times, byDate, today)) {
                    // Cada semana se imputa una sola vez: al periodo que contiene su último día o,
                    // si está en curso, al que contiene hoy.
                    val reference = if (w.isCurrent) today else w.end
                    if (reference.isBefore(start) || reference.isAfter(end) || w.required == 0) continue
                    if (w.isCurrent && !w.met) {
                        val elapsed = spanDays(w.start, today).toDouble() / spanDays(w.start, w.end)
                        expected += maxOf(w.required * elapsed, w.done.toDouble())
                        done += w.done
                    } else {
                        expected += w.required
                        done += min(w.done, w.required)
                    }
                }
                else -> {
                    var d = maxOf(start, span.start)
                    val last = minOf(end, span.end ?: end)
                    while (!d.isAfter(last)) {
                        if (f.isScheduledOn(d.dayOfWeek)) {
                            when (byDate[d]) {
                                LogStatus.DONE -> {
                                    done++
                                    expected++
                                }
                                LogStatus.SKIPPED -> Unit
                                LogStatus.RELAPSED -> expected++
                                else -> if (d != today) expected++
                            }
                        }
                        d = d.plusDays(1)
                    }
                }
            }
        }
        return Ratio(done, expected)
    }

    // ---------------------------------------------------------------- Fuerza

    /**
     * Media móvil exponencial sobre las ocurrencias evaluables: un fallo aislado la baja poco,
     * la constancia la sube de forma sostenida. 0..100.
     */
    fun strength(
        habit: Habit,
        byDate: Map<LocalDate, LogStatus>,
        today: LocalDate,
        schedule: List<ScheduleSegment> = emptyList(),
    ): Int {
        if (habit.startDate.isAfter(today)) return 0
        var score = 0.0
        val alphaWeek = 1 - 0.5.pow(1 / HALF_LIFE_WEEKS)
        val alphaDay = 1 - 0.5.pow(1 / HALF_LIFE_OCCURRENCES)
        for (span in HabitTimeline(habit, schedule).spans) {
            when (val f = span.frequency) {
                null -> Unit
                is HabitFrequency.TimesPerWeek -> for (w in weeks(habit.startDate, span, f.times, byDate, today)) {
                    if (w.required == 0 || (w.isCurrent && !w.met)) continue
                    score += alphaWeek * (min(1.0, w.done.toDouble() / w.required) - score)
                }
                else -> {
                    var d = span.start
                    val last = minOf(span.end ?: today, today)
                    while (!d.isAfter(last)) {
                        if (f.isScheduledOn(d.dayOfWeek)) {
                            when (byDate[d]) {
                                LogStatus.DONE -> score += alphaDay * (1 - score)
                                LogStatus.SKIPPED -> Unit
                                LogStatus.RELAPSED -> score -= alphaDay * score
                                else -> if (d != today) score -= alphaDay * score
                            }
                        }
                        d = d.plusDays(1)
                    }
                }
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
