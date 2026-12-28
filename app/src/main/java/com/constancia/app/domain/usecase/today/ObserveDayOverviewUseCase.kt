package com.constancia.app.domain.usecase.today

import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.WeekProgress
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.TaskRepository
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStatsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate
import javax.inject.Inject

/**
 * Resumen reactivo de un día: hábitos programados con su estado, cantidad, racha y progreso semanal,
 * y tareas (en "hoy" incluye las vencidas pendientes).
 */
class ObserveDayOverviewUseCase @Inject constructor(
    private val habitRepo: HabitRepository,
    private val taskRepo: TaskRepository,
) {
    operator fun invoke(date: LocalDate, today: LocalDate): Flow<DayOverview> {
        val tasksFlow = if (date == today) taskRepo.observeTodayTasks(today) else taskRepo.observeTasksForDate(date)
        return combine(habitRepo.observeActiveHistories(), tasksFlow) { histories, tasks ->
            DayOverview(
                date = date,
                isToday = date == today,
                isFuture = date.isAfter(today),
                habits = items(histories, date, today),
                tasks = tasks,
            )
        }.flowOn(Dispatchers.Default)
    }

    companion object {
        /** Lo que tocaba ese día según la frecuencia de entonces, más lo registrado. */
        fun items(histories: List<HabitHistory>, date: LocalDate, today: LocalDate): List<HabitDayItem> =
            histories.mapNotNull { h ->
                val habit = h.habit
                if (date.isBefore(habit.startDate)) return@mapNotNull null
                val log = h.logs.firstOrNull { it.date == date }
                if (log == null && !h.timeline().isScheduledOn(date)) return@mapNotNull null
                val byDate = h.statuses(today)
                HabitDayItem(
                    habit = habit,
                    status = log?.status,
                    note = log?.note,
                    weekProgress = HabitStatsCalculator.weekGoal(habit, byDate, date, today, h.schedule)
                        ?.let { WeekProgress(done = it.done, target = it.required) },
                    amount = log?.amount ?: 0,
                    streakDays = HabitStatsCalculator.streak(habit, byDate, today, h.schedule).currentDays,
                )
            }
    }
}
