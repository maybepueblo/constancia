package com.constancia.app.domain.usecase.today

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.WeekProgress
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/**
 * Resumen reactivo de un día: hábitos programados con su estado, progreso semanal de los
 * hábitos "X veces por semana" y tareas (en "hoy" incluye las vencidas pendientes).
 * Semana de lunes a domingo.
 */
class ObserveDayOverviewUseCase @Inject constructor(
    private val habitRepo: HabitRepository,
    private val taskRepo: TaskRepository,
    private val time: TimeProvider,
) {
    operator fun invoke(date: LocalDate): Flow<DayOverview> {
        val today = time.today()
        val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val tasksFlow = if (date == today) taskRepo.observeTodayTasks(today) else taskRepo.observeTasksForDate(date)

        return combine(
            habitRepo.observeHabitsScheduledOn(date),
            habitRepo.observeLogsInRange(weekStart, weekEnd),
            tasksFlow,
        ) { habits, weekLogs, tasks ->
            val dayLogs = weekLogs.filter { it.date == date }.associateBy { it.habitId }
            val doneThisWeek = weekLogs
                .filter { it.status == LogStatus.DONE }
                .groupingBy { it.habitId }
                .eachCount()

            val items = habits.map { habit ->
                val log = dayLogs[habit.id]
                HabitDayItem(
                    habit = habit,
                    status = log?.status,
                    note = log?.note,
                    weekProgress = (habit.frequency as? HabitFrequency.TimesPerWeek)?.let {
                        WeekProgress(done = doneThisWeek[habit.id] ?: 0, target = it.times)
                    },
                )
            }
            DayOverview(
                date = date,
                isToday = date == today,
                isFuture = date.isAfter(today),
                habits = items,
                tasks = tasks,
            )
        }
    }
}
