package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.stats.widgetPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue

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

    // ------------------------------------------------------ Widget: hoy no está completo con uno solo

    private val weekly = HabitFrequency.TimesPerWeek(3)

    @Test fun `hacer uno de tres semanales no completa el dia`() {
        val s = GlobalStreakCalculator.compute(
            listOf(HabitHistory(habit(1, weekly), logs(1, today)), HabitHistory(habit(2, weekly), emptyList()), HabitHistory(habit(3, weekly), emptyList())),
            today,
        )
        assertEquals(DayState.PENDING, s.todayState)
        assertEquals(1, s.todayDone)
        assertEquals(3, s.todayRequired)
        assertNotEquals(WidgetPose.SUMMIT, s.widgetPose())
    }

    @Test fun `el diario hecho no tapa los semanales pendientes, pero la racha no peligra`() {
        val s = GlobalStreakCalculator.compute(
            listOf(HabitHistory(habit(1), logs(1, *days(0, 5))), HabitHistory(habit(2, weekly, today.minusDays(1)), emptyList())),
            today,
        )
        assertEquals(DayState.PENDING, s.todayState)
        assertEquals(WidgetPose.PUSHING, s.widgetPose())
        assertEquals(5, s.currentDays)
        assertFalse(s.atRisk)
    }

    @Test fun `un semanal con el objetivo cumplido ya no se pide`() {
        // Jueves 3/12: lunes, martes y miércoles hechos.
        val thursday = LocalDate.of(2026, 12, 3)
        val done = (1L..3L).map { thursday.minusDays(it) }.toTypedArray()
        val s = GlobalStreakCalculator.compute(
            listOf(HabitHistory(habit(1), logs(1, thursday, *done)), HabitHistory(habit(2, weekly, thursday.minusDays(3)), logs(2, *done))),
            thursday,
        )
        assertEquals(DayState.COMPLETE, s.todayState)
        assertEquals(1, s.todayRequired)
    }

    @Test fun `una semana sin cumplir rompe la racha el domingo`() {
        // Del lunes 16/11 al domingo 29/11: el diario perfecto; el semanal cumple la primera semana y falla la segunda.
        val monday = LocalDate.of(2026, 11, 16)
        val daily = HabitHistory(habit(1, start = monday), logs(1, *(0L..15L).map { monday.plusDays(it) }.toTypedArray()))
        val week = HabitHistory(
            habit(2, weekly, monday),
            logs(2, monday, monday.plusDays(1), monday.plusDays(2), monday.plusDays(7), today),
        )
        val s = GlobalStreakCalculator.compute(listOf(daily, week), today)
        assertEquals(DayState.PARTIAL, GlobalStreakCalculator.week(listOf(daily, week), monday.plusWeeks(1), today)[6])
        assertEquals(2, s.currentDays) // lunes 30 y hoy
        assertEquals(13, s.bestDays)
    }

    @Test fun `el domingo un semanal sin cumplir pone la racha en peligro`() {
        val sunday = LocalDate.of(2026, 12, 6)
        val s = GlobalStreakCalculator.compute(
            listOf(HabitHistory(habit(1, weekly, LocalDate.of(2026, 11, 30)), logs(1, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1)))),
            sunday,
        )
        assertTrue(s.atRisk)
    }

    @Test fun `la semana en la que se crea un semanal no rompe nada`() {
        val saturday = LocalDate.of(2026, 11, 28)
        val s = GlobalStreakCalculator.compute(
            listOf(HabitHistory(habit(1), logs(1, *days(0, 9))), HabitHistory(habit(2, weekly, saturday), logs(2, today))),
            today,
        )
        assertEquals(10, s.currentDays)
    }

    @Test fun `una recaida hoy rompe la racha y un dia limpio no pide nada`() {
        val avoid = habit(2).copy(kind = HabitKind.AVOID)
        val daily = HabitHistory(habit(1), logs(1, *days(0, 30)))
        val clean = GlobalStreakCalculator.compute(listOf(daily, HabitHistory(avoid, emptyList())), today)
        assertEquals(DayState.COMPLETE, clean.todayState)
        assertEquals(1, clean.todayRequired)
        assertEquals(31, clean.currentDays)
        val relapse = GlobalStreakCalculator.compute(
            listOf(daily, HabitHistory(avoid, logs(2, today, status = LogStatus.RELAPSED))), today,
        )
        assertEquals(0, relapse.currentDays)
        assertEquals(WidgetPose.WAVING, relapse.widgetPose())
    }

    @Test fun `a medias no es hecho`() {
        val water = habit(1).copy(kind = HabitKind.COUNT, target = 8)
        val s = GlobalStreakCalculator.compute(listOf(HabitHistory(water, logs(1, today, status = LogStatus.PARTIAL))), today)
        assertEquals(DayState.PENDING, s.todayState)
        assertEquals(0, s.todayDone)
    }
}
