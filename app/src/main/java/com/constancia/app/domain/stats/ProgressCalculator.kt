package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import java.time.LocalDate
import java.time.YearMonth

/** Un hábito con su historial completo. */
data class HabitHistory(val habit: Habit, val logs: List<HabitLog>)

/** Celda del mapa de calor. level: 0..1; null = sin nada programado ese día. */
data class HeatCell(val date: LocalDate, val level: Float?, val done: Int)

data class MonthRate(val month: YearMonth, val rate: Float?)

data class ProgressSummary(
    val habits: List<HabitStats>,
    val heatmap: List<HeatCell>,
    val monthly: List<MonthRate>,
    val totalCompletions: Int,
    val monthRate: Float?,
    val bestCurrentStreakDays: Int,
)

object ProgressCalculator {

    const val HEATMAP_WEEKS = 52
    const val MONTHS_OF_EVOLUTION = 6

    fun summary(histories: List<HabitHistory>, today: LocalDate): ProgressSummary {
        val stats = histories.map { HabitStatsCalculator.compute(it.habit, it.logs, today) }
        val heatFrom = HabitStatsCalculator.weekStart(today).minusWeeks((HEATMAP_WEEKS - 1).toLong())
        val currentMonth = YearMonth.from(today)
        return ProgressSummary(
            habits = stats,
            heatmap = globalHeatmap(histories, heatFrom, today),
            monthly = monthlyEvolution(histories, today, MONTHS_OF_EVOLUTION),
            totalCompletions = stats.sumOf { it.totalCompletions },
            monthRate = aggregateRatio(histories, currentMonth.atDay(1), currentMonth.atEndOfMonth(), today).value,
            bestCurrentStreakDays = stats.maxOfOrNull { it.streak.currentDays } ?: 0,
        )
    }

    /**
     * Mapa de calor global: por día, cumplidos / esperados. Los hábitos semanales solo cuentan
     * como esperados el día en que se hacen (no "manchan" los días de descanso).
     */
    fun globalHeatmap(histories: List<HabitHistory>, from: LocalDate, today: LocalDate): List<HeatCell> {
        val maps = histories.map { it.habit to it.logs.associate { l -> l.date to l.status } }
        val cells = ArrayList<HeatCell>()
        var d = from
        while (!d.isAfter(today)) {
            var done = 0
            var expected = 0
            for ((habit, byDate) in maps) {
                if (d.isBefore(habit.startDate)) continue
                val status = byDate[d]
                val weekly = habit.frequency is HabitFrequency.TimesPerWeek
                when {
                    status == LogStatus.DONE -> {
                        done++
                        expected++
                    }
                    status == LogStatus.SKIPPED -> Unit
                    !weekly && habit.frequency.isScheduledOn(d.dayOfWeek) && d != today -> expected++
                }
            }
            val level = if (expected == 0) null else done.toFloat() / expected
            cells += HeatCell(d, level, done)
            d = d.plusDays(1)
        }
        return cells
    }

    /** Mapa de calor de un hábito: 1 = cumplido, 0.35 = justificado, 0 = no cumplido, null = no programado. */
    fun habitHeatmap(history: HabitHistory, from: LocalDate, today: LocalDate): List<HeatCell> {
        val habit = history.habit
        val byDate = history.logs.associate { it.date to it.status }
        val weekly = habit.frequency is HabitFrequency.TimesPerWeek
        val cells = ArrayList<HeatCell>()
        var d = from
        while (!d.isAfter(today)) {
            val status = byDate[d]
            val level = when {
                d.isBefore(habit.startDate) -> null
                status == LogStatus.DONE -> 1f
                status == LogStatus.SKIPPED -> 0.35f
                weekly -> null
                !habit.frequency.isScheduledOn(d.dayOfWeek) -> null
                d == today -> null
                else -> 0f
            }
            cells += HeatCell(d, level, if (status == LogStatus.DONE) 1 else 0)
            d = d.plusDays(1)
        }
        return cells
    }

    /** Cumplimiento global de cada uno de los últimos [months] meses (incluido el actual). */
    fun monthlyEvolution(histories: List<HabitHistory>, today: LocalDate, months: Int): List<MonthRate> {
        val current = YearMonth.from(today)
        return (months - 1 downTo 0).map { offset ->
            val month = current.minusMonths(offset.toLong())
            MonthRate(month, aggregateRatio(histories, month.atDay(1), month.atEndOfMonth(), today).value)
        }
    }

    fun aggregateRatio(histories: List<HabitHistory>, from: LocalDate, to: LocalDate, today: LocalDate): Ratio =
        histories.fold(Ratio.ZERO) { acc, h ->
            acc + HabitStatsCalculator.ratio(h.habit, h.logs.associate { it.date to it.status }, from, to, today)
        }
}
