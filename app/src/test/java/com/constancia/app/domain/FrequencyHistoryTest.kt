package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.ScheduleSegment
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.HabitTimeline
import com.constancia.app.domain.usecase.habit.RestoreLogUseCase
import com.constancia.app.domain.usecase.habit.ToggleHabitUseCase
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import com.constancia.app.domain.usecase.today.ObserveDayOverviewUseCase
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.YearMonth

/** Cambiar la frecuencia, archivar y restaurar no deben reescribir el pasado. */
class FrequencyHistoryTest {

    private val today = LocalDate.of(2026, 12, 27) // domingo
    private val mwf = HabitFrequency.SpecificDays(setOf(MONDAY, WEDNESDAY, FRIDAY))

    private fun habit(start: LocalDate, frequency: HabitFrequency) =
        Habit(id = 1, name = "H", iconKey = "x", colorArgb = 0, startDate = start, frequency = frequency)

    private fun done(dates: List<LocalDate>) = dates.associateWith { LogStatus.DONE }
    private fun days(from: LocalDate, to: LocalDate) =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

    @Test fun `pasar de L-X-V a diario no rompe la racha anterior`() {
        val start = LocalDate.of(2026, 12, 7) // lunes
        val change = LocalDate.of(2026, 12, 21) // lunes
        val logs = done(days(start, change.minusDays(1)).filter { it.dayOfWeek in mwf.days } + days(change, today))
        val h = habit(start, HabitFrequency.Daily)
        val schedule = listOf(ScheduleSegment(start, mwf), ScheduleSegment(change, HabitFrequency.Daily))

        assertEquals(21, HabitStatsCalculator.streak(h, logs, today, schedule).currentDays)
        assertEquals(1f, HabitStatsCalculator.ratio(h, logs, start, today, today, schedule).value)
        // Sin historial (como en la v1.1) la misma racha se habría quedado en 7 días.
        assertEquals(7, HabitStatsCalculator.streak(h, logs, today).currentDays)
    }

    @Test fun `semana partida por un cambio exige la parte proporcional`() {
        val start = LocalDate.of(2026, 12, 7)
        val change = LocalDate.of(2026, 12, 17) // jueves: quedan 4 días de semana
        val h = habit(start, HabitFrequency.TimesPerWeek(3))
        val schedule = listOf(ScheduleSegment(start, HabitFrequency.Daily), ScheduleSegment(change, h.frequency))
        // Del jueves al domingo basta con 1 (3 × 4 / 7).
        val logs = done(days(start, change)) + done(days(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23)))
        assertEquals(21, HabitStatsCalculator.streak(h, logs, today, schedule).currentDays)
    }

    @Test fun `la pausa cierra la racha pero no baja la constancia`() {
        val start = LocalDate.of(2026, 12, 1)
        val h = habit(start, HabitFrequency.Daily)
        val schedule = listOf(
            ScheduleSegment(start, HabitFrequency.Daily),
            ScheduleSegment(LocalDate.of(2026, 12, 11), null),
            ScheduleSegment(LocalDate.of(2026, 12, 25), HabitFrequency.Daily),
        )
        val logs = done(days(start, LocalDate.of(2026, 12, 10)) + days(LocalDate.of(2026, 12, 25), today))
        val streak = HabitStatsCalculator.streak(h, logs, today, schedule)
        assertEquals(3, streak.currentDays)
        assertEquals(10, streak.bestDays)
        assertEquals(1f, HabitStatsCalculator.ratio(h, logs, start, today, today, schedule).value)
    }

    @Test fun `la racha global no exige habitos en pausa`() {
        val start = LocalDate.of(2026, 12, 1)
        val a = habit(start, HabitFrequency.Daily)
        val b = a.copy(id = 2)
        fun logs(id: Long, d: List<LocalDate>) = d.map { HabitLog(id, it, LogStatus.DONE, null) }
        val resumed = LocalDate.of(2026, 12, 26)
        val histories = listOf(
            HabitHistory(a, logs(1, days(start, today))),
            HabitHistory(
                b,
                logs(2, days(start, LocalDate.of(2026, 12, 9)) + days(resumed, today)),
                listOf(
                    ScheduleSegment(start, HabitFrequency.Daily),
                    ScheduleSegment(LocalDate.of(2026, 12, 10), null),
                    ScheduleSegment(resumed, HabitFrequency.Daily),
                ),
            ),
        )
        assertEquals(27, GlobalStreakCalculator.compute(histories, today).currentDays)
    }

    @Test fun `un cambio deshecho no deja tramos repetidos`() {
        val start = LocalDate.of(2026, 12, 1)
        val h = habit(start, HabitFrequency.Daily)
        val timeline = HabitTimeline(
            h,
            listOf(ScheduleSegment(start, HabitFrequency.Daily), ScheduleSegment(today, HabitFrequency.Daily)),
        )
        assertEquals(1, timeline.spans.size)
    }

    @Test fun `la semana en curso solo cuenta en un mes`() {
        val now = LocalDate.of(2026, 12, 1) // martes; la semana empezó en noviembre
        val h = habit(LocalDate.of(2026, 11, 30), HabitFrequency.TimesPerWeek(3))
        val logs = done(listOf(LocalDate.of(2026, 11, 30)))
        val nov = YearMonth.of(2026, 11)
        assertNull(HabitStatsCalculator.ratio(h, logs, nov.atDay(1), nov.atEndOfMonth(), now).value)
    }

    @Test fun `el dia muestra los habitos con la frecuencia de entonces`() = runTest {
        val start = LocalDate.of(2026, 12, 7)
        val repo = FakeHabitRepository(listOf(habit(start, HabitFrequency.Daily)))
        repo.schedules = mapOf(
            1L to listOf(ScheduleSegment(start, mwf), ScheduleSegment(LocalDate.of(2026, 12, 21), HabitFrequency.Daily)),
        )
        val observe = ObserveDayOverviewUseCase(repo, NoTasks)
        assertEquals(0, observe(LocalDate.of(2026, 12, 8), today).first().habits.size) // martes: no tocaba
        assertEquals(1, observe(LocalDate.of(2026, 12, 22), today).first().habits.size) // martes: ya diario
        // Un registro hecho en un día libre se sigue viendo.
        repo.setStatus(1, LocalDate.of(2026, 12, 8), LogStatus.DONE)
        assertEquals(1, observe(LocalDate.of(2026, 12, 8), today).first().habits.size)
    }

    @Test fun `deshacer un desmarcado recupera la nota`() = runTest {
        val repo = FakeHabitRepository(listOf(habit(today, HabitFrequency.Daily)))
        val time = FixedTime(today)
        val toggle = ToggleHabitUseCase(repo, time, EvaluateMilestonesUseCase(repo, FakeMilestones(), time), FakeScheduler())
        repo.saveNote(1, today, "30 páginas")
        val result = toggle(1, today)!!
        assertEquals(false, result.done)
        assertNull(repo.getLog(1, today))
        RestoreLogUseCase(repo)(result.lost!!)
        assertEquals("30 páginas", repo.getLog(1, today)?.note)
    }

    private object NoTasks : TaskRepository {
        private val none: Flow<List<Task>> = flowOf(emptyList())
        override fun observeTodayTasks(today: LocalDate) = none
        override fun observeTasksForDate(date: LocalDate) = none
        override fun observeUpcoming(after: LocalDate) = none
        override fun observeUndated() = none
        override fun observeTask(id: Long): Flow<Task?> = flowOf(null)
        override suspend fun createTask(task: NewTask): Long = error("no usado")
        override suspend fun getTask(id: Long): Task? = null
        override suspend fun updateTask(id: Long, edit: TaskEdit) = Unit
        override suspend fun addSubtask(taskId: Long, title: String) = Unit
        override suspend fun deleteSubtask(id: Long) = Unit
        override suspend fun complete(id: Long): Long? = null
        override suspend fun reopen(id: Long): Long? = null
        override suspend fun setSubtaskCompleted(id: Long, completed: Boolean) = Unit
        override suspend fun reschedule(id: Long, newDate: LocalDate) = Unit
        override suspend fun rollOverOverdue(today: LocalDate): Int = 0
        override suspend fun deleteTask(id: Long) = Unit
        override suspend fun restoreDeletedTask(id: Long): Boolean = false
    }
}
