package com.constancia.app.domain.stats

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.LogStatus
import java.time.LocalDate

data class HabitWeek(
    val habit: Habit,
    /** 0..1; null si esa semana no tocaba. */
    val rate: Float?,
    val previousRate: Float?,
    val done: Int,
)

data class WeeklySummary(
    val weekStart: LocalDate,
    val isCurrent: Boolean,
    val rate: Float?,
    val previousRate: Float?,
    /** Días en los que se cumplió todo. */
    val completeDays: Int,
    val completions: Int,
    /** De mejor a peor; los que no tocaban, al final. */
    val habits: List<HabitWeek>,
) {
    /** Diferencia con la semana anterior en puntos porcentuales; null si falta alguna. */
    val changePoints: Int?
        get() = if (rate == null || previousRate == null) null else Math.round((rate - previousRate) * 100)
    val best: HabitWeek? get() = habits.firstOrNull { (it.rate ?: 0f) >= GOOD_RATE }
    val worst: HabitWeek? get() = habits.lastOrNull { it.rate != null }?.takeIf { it.rate!! < GOOD_RATE }

    private companion object {
        const val GOOD_RATE = 0.8f
    }
}

object WeeklySummaryCalculator {

    fun compute(histories: List<HabitHistory>, weekStart: LocalDate, today: LocalDate): WeeklySummary {
        val end = weekStart.plusDays(6)
        val prevStart = weekStart.minusWeeks(1)
        val prevEnd = weekStart.minusDays(1)
        var total = Ratio.ZERO
        var previous = Ratio.ZERO
        val rows = histories.map { h ->
            val byDate = h.statuses(today)
            val now = HabitStatsCalculator.ratio(h.habit, byDate, weekStart, end, today, h.schedule)
            val before = HabitStatsCalculator.ratio(h.habit, byDate, prevStart, prevEnd, today, h.schedule)
            total += now
            previous += before
            HabitWeek(
                habit = h.habit,
                rate = now.value,
                previousRate = before.value,
                done = byDate.count { (d, s) -> s == LogStatus.DONE && d >= weekStart && d <= end && d <= today },
            )
        }
        val days = GlobalStreakCalculator.week(histories, weekStart, today)
        return WeeklySummary(
            weekStart = weekStart,
            isCurrent = !today.isAfter(end),
            rate = total.value,
            previousRate = previous.value,
            completeDays = days.count { it == DayState.COMPLETE },
            completions = rows.sumOf { it.done },
            habits = rows.sortedWith(compareByDescending<HabitWeek> { it.rate ?: -1f }.thenBy { it.habit.sortOrder }),
        )
    }
}
