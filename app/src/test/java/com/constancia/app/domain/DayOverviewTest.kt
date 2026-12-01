package com.constancia.app.domain

import com.constancia.app.core.time.DayOfWeekMask
import com.constancia.app.domain.model.DayOverview
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.WeekProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DayOverviewTest {

    private val date = LocalDate.of(2026, 11, 26)

    private fun habit(id: Long, frequency: HabitFrequency = HabitFrequency.Daily) = Habit(
        id = id, name = "H$id", iconKey = "check_circle", colorArgb = 0, startDate = date, frequency = frequency,
    )

    @Test
    fun `los dias justificados no cuentan para el progreso`() {
        val overview = DayOverview(
            date = date, isToday = true, isFuture = false, tasks = emptyList(),
            habits = listOf(
                HabitDayItem(habit(1), LogStatus.DONE, null, null),
                HabitDayItem(habit(2), LogStatus.SKIPPED, null, null),
                HabitDayItem(habit(3), null, null, null),
            ),
        )
        assertEquals(2, overview.totalCount)
        assertEquals(1, overview.completedCount)
        assertEquals(0.5f, overview.progress)
    }

    @Test
    fun `un habito semanal con objetivo cumplido no baja el progreso`() {
        val weekly = habit(1, HabitFrequency.TimesPerWeek(3))
        val overview = DayOverview(
            date = date, isToday = true, isFuture = false, tasks = emptyList(),
            habits = listOf(
                HabitDayItem(weekly, null, null, WeekProgress(done = 3, target = 3)),
                HabitDayItem(habit(2), LogStatus.DONE, null, null),
            ),
        )
        assertEquals(1, overview.totalCount)
        assertEquals(1f, overview.progress)
    }

    @Test
    fun `mascara de dias ida y vuelta`() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)
        val mask = DayOfWeekMask.toMask(days)
        assertEquals(days, DayOfWeekMask.fromMask(mask))
        assertTrue(DayOfWeekMask.contains(mask, DayOfWeek.SUNDAY))
        assertEquals(0b111_1111, DayOfWeekMask.toMask(DayOfWeek.entries.toSet()))
    }
}
