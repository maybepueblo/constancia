package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.HabitHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class GlobalStreakCalculatorTest {

    // Martes 1/12/2026
    private val today = LocalDate.of(2026, 12, 1)

    private fun habit(id: Long, frequency: HabitFrequency = HabitFrequency.Daily, start: LocalDate = today.minusDays(30)) =
        Habit(id = id, name = "H$id", iconKey = "x", colorArgb = 0, startDate = start, frequency = frequency)

    private fun logs(id: Long, vararg dates: LocalDate, status: LogStatus = LogStatus.DONE) =
        dates.map { HabitLog(id, it, status, null) }

    private fun days(from: Long, to: Long) = (from..to).map { today.minusDays(it) }.toTypedArray()

    @Test fun `cuenta dias completos y hoy pendiente no rompe`() {
        val a = HabitHistory(habit(1), logs(1, *days(1, 5)))
        val b = HabitHistory(habit(2), logs(2, *days(1, 5)))
        val s = GlobalStreakCalculator.compute(listOf(a, b), today)
        assertEquals(5, s.currentDays)
        assertEquals(DayState.PENDING, s.todayState)
        assertEquals(2, s.todayRemaining)
    }

    @Test fun `un dia a medias rompe la racha`() {
        val a = HabitHistory(habit(1), logs(1, *days(0, 5)))
        val b = HabitHistory(habit(2), logs(2, *days(0, 2)) + logs(2, *days(4, 5)))
        val s = GlobalStreakCalculator.compute(listOf(a, b), today)
        assertEquals(3, s.currentDays) // hoy, ayer y anteayer
        assertEquals(DayState.COMPLETE, s.todayState)
    }

    @Test fun `justificados y dias libres no rompen`() {
        val lv = habit(1, HabitFrequency.SpecificDays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        // Lunes 30/11 cumplido, viernes 27/11 justificado, lunes 23/11 cumplido
        val h = HabitHistory(
            lv,
            logs(1, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 23)) +
                logs(1, LocalDate.of(2026, 11, 27), status = LogStatus.SKIPPED),
        )
        val s = GlobalStreakCalculator.compute(listOf(h), today)
        assertEquals(2, s.currentDays)
        assertEquals(DayState.REST, s.todayState)
    }

    @Test fun `semana actual de lunes a domingo`() {
        val h = HabitHistory(habit(1), logs(1, LocalDate.of(2026, 11, 30)))
        val s = GlobalStreakCalculator.compute(listOf(h), today)
        assertEquals(DayState.COMPLETE, s.week[0])
        assertEquals(DayState.PENDING, s.week[1])
        assertEquals(DayState.FUTURE, s.week[6])
    }

    @Test fun `mejor racha historica`() {
        val h = HabitHistory(habit(1), logs(1, *days(10, 20)) + logs(1, *days(1, 3)))
        val s = GlobalStreakCalculator.compute(listOf(h), today)
        assertEquals(3, s.currentDays)
        assertEquals(11, s.bestDays)
    }

    @Test fun `sin habitos`() {
        val s = GlobalStreakCalculator.compute(emptyList(), today)
        assertFalse(s.hasHabits)
        assertEquals(0, s.currentDays)
    }
}
