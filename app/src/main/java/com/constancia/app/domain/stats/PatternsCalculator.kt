package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import java.time.DayOfWeek
import java.time.LocalDate

/** Algo que se repite en los datos. Los porcentajes van de 0 a 100. */
sealed interface Pattern {
    /** [habit] = null: vale para todos los hábitos juntos. */
    data class WeakDay(val habit: Habit?, val day: DayOfWeek, val rate: Int, val average: Int) : Pattern
    data class StrongDay(val day: DayOfWeek, val rate: Int, val average: Int) : Pattern

    /** Los días que se hace [first] también se hace [second] mucho más que el resto. */
    data class Together(val first: Habit, val second: Habit, val with: Int, val without: Int) : Pattern
    data class Trend(val habit: Habit, val before: Int, val now: Int) : Pattern
}

/**
 * Busca patrones en las últimas 12 semanas. Es deliberadamente prudente: pide un mínimo de días y
 * una diferencia grande, porque con pocos datos cualquier casualidad parece una regla.
 */
object PatternsCalculator {
    const val WEEKS = 12
    private const val MIN_WEEKDAY_SAMPLES = 4
    private const val MIN_WEEKDAYS = 3
    private const val WEEKDAY_GAP = 0.20
    private const val MIN_PAIR_SAMPLES = 6
    private const val PAIR_GAP = 0.30
    private const val MAX_PAIRS = 3
    private const val MAX_HABIT_DAYS = 2
    private const val TREND_WEEKS = 4
    private const val TREND_GAP = 0.20f
    private const val MAX_TRENDS = 3

    private class Tally {
        var done = 0
        var total = 0
        val rate: Double get() = if (total == 0) 0.0 else done.toDouble() / total
        fun add(success: Boolean) {
            total++
            if (success) done++
        }
    }

    fun compute(histories: List<HabitHistory>, today: LocalDate): List<Pattern> {
        val from = today.minusWeeks(WEEKS.toLong())
        // true = cumplido, false = fallado; los días que no contaban no aparecen. Hoy no se mira.
        val daily = histories.associateWith { evaluable(it, from, today) }
        return weekdays(daily) + pairs(daily) + trends(histories, today)
    }

    private fun evaluable(h: HabitHistory, from: LocalDate, today: LocalDate): Map<LocalDate, Boolean> {
        val timeline = h.timeline()
        val byDate = h.statuses(today)
        val result = LinkedHashMap<LocalDate, Boolean>()
        var d = maxOf(from, h.habit.startDate)
        while (d.isBefore(today)) {
            if (byDate[d] != LogStatus.SKIPPED && timeline.isScheduledOn(d)) result[d] = byDate[d] == LogStatus.DONE
            d = d.plusDays(1)
        }
        return result
    }

    /** Un hábito semanal no "falla" un día concreto: queda fuera del análisis por día. */
    private fun isDayBased(h: HabitHistory) = h.habit.frequency !is HabitFrequency.TimesPerWeek

    private fun weekdays(daily: Map<HabitHistory, Map<LocalDate, Boolean>>): List<Pattern> {
        val dayBased = daily.filterKeys(::isDayBased)
        val all = tally(dayBased.values)
        val result = ArrayList<Pattern>()
        extremes(all)?.let { (weak, strong, average) ->
            weak?.let { result += Pattern.WeakDay(null, it.key, percent(it.value.rate), percent(average)) }
            strong?.let { result += Pattern.StrongDay(it.key, percent(it.value.rate), percent(average)) }
        }
        val globalWeak = (result.firstOrNull() as? Pattern.WeakDay)?.day
        result += dayBased.mapNotNull { (h, days) ->
            val (weak, _, average) = extremes(tally(listOf(days))) ?: return@mapNotNull null
            weak?.takeIf { it.key != globalWeak }
                ?.let { Pattern.WeakDay(h.habit, it.key, percent(it.value.rate), percent(average)) }
        }.sortedByDescending { it.average - it.rate }.take(MAX_HABIT_DAYS)
        return result
    }

    private fun tally(maps: Collection<Map<LocalDate, Boolean>>): Map<DayOfWeek, Tally> {
        val result = sortedMapOf<DayOfWeek, Tally>()
        for (m in maps) for ((d, ok) in m) result.getOrPut(d.dayOfWeek) { Tally() }.add(ok)
        return result
    }

    private data class Extremes(
        val weak: Map.Entry<DayOfWeek, Tally>?,
        val strong: Map.Entry<DayOfWeek, Tally>?,
        val average: Double,
    )

    private fun extremes(byDay: Map<DayOfWeek, Tally>): Extremes? {
        val days = byDay.entries.filter { it.value.total >= MIN_WEEKDAY_SAMPLES }
        if (days.size < MIN_WEEKDAYS) return null
        fun othersRate(day: DayOfWeek): Double {
            val others = days.filter { it.key != day }
            return others.sumOf { it.value.done }.toDouble() / others.sumOf { it.value.total }
        }
        val average = days.sumOf { it.value.done }.toDouble() / days.sumOf { it.value.total }
        val weak = days.minBy { it.value.rate }.takeIf { othersRate(it.key) - it.value.rate >= WEEKDAY_GAP }
        val strong = days.maxBy { it.value.rate }.takeIf { it.value.rate - othersRate(it.key) >= WEEKDAY_GAP }
        return Extremes(weak, strong, average)
    }

    private fun pairs(daily: Map<HabitHistory, Map<LocalDate, Boolean>>): List<Pattern> {
        val items = daily.entries.filter { it.key.habit.kind != HabitKind.AVOID }
        val found = ArrayList<Pattern.Together>()
        for (a in items.indices) for (b in a + 1 until items.size) {
            val candidates = listOfNotNull(
                together(items[a].key.habit, items[a].value, items[b].key.habit, items[b].value),
                together(items[b].key.habit, items[b].value, items[a].key.habit, items[a].value),
            )
            // Solo una dirección por pareja: la más marcada.
            candidates.maxByOrNull { it.with - it.without }?.let { found += it }
        }
        return found.sortedByDescending { it.with - it.without }.take(MAX_PAIRS)
    }

    private fun together(
        first: Habit,
        firstDays: Map<LocalDate, Boolean>,
        second: Habit,
        secondDays: Map<LocalDate, Boolean>,
    ): Pattern.Together? {
        val with = Tally()
        val without = Tally()
        for ((d, did) in firstDays) {
            val other = secondDays[d] ?: continue
            (if (did) with else without).add(other)
        }
        if (with.total < MIN_PAIR_SAMPLES || without.total < MIN_PAIR_SAMPLES) return null
        if (with.rate - without.rate < PAIR_GAP) return null
        return Pattern.Together(first, second, percent(with.rate), percent(without.rate))
    }

    /** Últimas 4 semanas cerradas frente a las 4 anteriores. */
    private fun trends(histories: List<HabitHistory>, today: LocalDate): List<Pattern> {
        val end = HabitStatsCalculator.weekStart(today).minusDays(1)
        val middle = end.minusWeeks(TREND_WEEKS.toLong())
        val start = middle.minusWeeks(TREND_WEEKS.toLong())
        return histories.mapNotNull { h ->
            if (h.habit.startDate.isAfter(start.plusDays(1))) return@mapNotNull null
            val byDate = h.statuses(today)
            val before = HabitStatsCalculator.ratio(h.habit, byDate, start.plusDays(1), middle, today, h.schedule).value
            val now = HabitStatsCalculator.ratio(h.habit, byDate, middle.plusDays(1), end, today, h.schedule).value
            if (before == null || now == null || kotlin.math.abs(now - before) < TREND_GAP) return@mapNotNull null
            Pattern.Trend(h.habit, percent(before.toDouble()), percent(now.toDouble()))
        }.sortedByDescending { kotlin.math.abs(it.now - it.before) }.take(MAX_TRENDS)
    }

    private fun percent(value: Double): Int = Math.round(value * 100).toInt()
}
