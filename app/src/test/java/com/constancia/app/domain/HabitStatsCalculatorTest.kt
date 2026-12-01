package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.MilestoneRules
import com.constancia.app.domain.stats.ProgressCalculator
import com.constancia.app.domain.stats.StreakUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class HabitStatsCalculatorTest {

    // Jueves 26/11/2026
    private val today = LocalDate.of(2026, 11, 26)

    private fun habit(start: LocalDate, frequency: HabitFrequency = HabitFrequency.Daily) = Habit(
        id = 1, name = "H", iconKey = "x", colorArgb = 0, startDate = start, frequency = frequency,
    )

    private fun done(vararg dates: LocalDate) = dates.map { HabitLog(1, it, LogStatus.DONE, null) }
    private fun skipped(vararg dates: LocalDate) = dates.map { HabitLog(1, it, LogStatus.SKIPPED, null) }
    private fun range(from: LocalDate, to: LocalDate): Array<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList().toTypedArray()

    private fun streakOf(h: Habit, logs: List<HabitLog>) =
        HabitStatsCalculator.streak(h, logs.associate { it.date to it.status }, today)

    // ------------------------------------------------------------ Diario

    @Test fun `hoy pendiente no rompe la racha`() {
        val h = habit(today.minusDays(9))
        val s = streakOf(h, done(*range(today.minusDays(9), today.minusDays(1))))
        assertEquals(9, s.currentDays)
        assertEquals(9, s.currentCount)
    }

    @Test fun `hoy cumplido suma`() {
        val h = habit(today.minusDays(9))
        assertEquals(10, streakOf(h, done(*range(today.minusDays(9), today))).currentDays)
    }

    @Test fun `un fallo ayer rompe la racha y guarda la mejor`() {
        val h = habit(today.minusDays(20))
        val logs = done(*range(today.minusDays(20), today.minusDays(6))) + done(today)
        val s = streakOf(h, logs)
        assertEquals(1, s.currentDays)
        assertEquals(15, s.bestDays)
    }

    @Test fun `dia justificado congela la racha sin sumar`() {
        val h = habit(today.minusDays(10))
        // 10 días: 9 cumplidos + 1 justificado en medio, hoy pendiente
        val logs = done(*range(today.minusDays(10), today.minusDays(6))) +
            skipped(today.minusDays(5)) +
            done(*range(today.minusDays(4), today.minusDays(1)))
        val s = streakOf(h, logs)
        assertEquals(9, s.currentDays)
        assertEquals(9, s.currentCount)
    }

    // ------------------------------------------------------------ Días concretos

    @Test fun `dias concretos cuenta dias naturales y no penaliza dias libres`() {
        // L-X-V desde el lunes 2/11. Cumplido todo hasta el miércoles 25/11. Hoy jueves (libre).
        val h = habit(LocalDate.of(2026, 11, 2), HabitFrequency.SpecificDays(setOf(MONDAY, WEDNESDAY, FRIDAY)))
        val dates = range(LocalDate.of(2026, 11, 2), today).filter { it.dayOfWeek in setOf(MONDAY, WEDNESDAY, FRIDAY) }
        val s = streakOf(h, done(*dates.toTypedArray()))
        assertEquals(25, s.currentDays) // del 2/11 al 26/11
        assertEquals(11, s.currentCount)
    }

    // ------------------------------------------------------------ Semanal

    @Test fun `semanal semana en curso pendiente no rompe`() {
        // 3 veces/semana desde el lunes 9/11. Semanas del 9 y 16 cumplidas; semana actual (23) con 1.
        val h = habit(LocalDate.of(2026, 11, 9), HabitFrequency.TimesPerWeek(3))
        val logs = done(
            LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 11),
            LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 18), LocalDate.of(2026, 11, 20),
            LocalDate.of(2026, 11, 24),
        )
        val s = streakOf(h, logs)
        assertEquals(StreakUnit.WEEKS, s.unit)
        assertEquals(2, s.currentCount)
        assertEquals(14, s.currentDays) // 9/11 al domingo 22/11
    }

    @Test fun `semanal semana pasada incompleta rompe al acabar la semana`() {
        val h = habit(LocalDate.of(2026, 11, 9), HabitFrequency.TimesPerWeek(3))
        val logs = done(
            LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 11),
            LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 18), // solo 2 la semana del 16
        )
        val s = streakOf(h, logs)
        assertEquals(0, s.currentCount)
        assertEquals(1, s.bestCount)
    }

    @Test fun `semanal justificar reduce el objetivo de la semana`() {
        val h = habit(LocalDate.of(2026, 11, 16), HabitFrequency.TimesPerWeek(3))
        val logs = done(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 18)) + skipped(LocalDate.of(2026, 11, 20))
        assertEquals(1, streakOf(h, logs).currentCount)
    }

    @Test fun `semanal semana actual cumplida cuenta hasta hoy`() {
        val h = habit(LocalDate.of(2026, 11, 23), HabitFrequency.TimesPerWeek(2))
        val s = streakOf(h, done(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 25)))
        assertEquals(1, s.currentCount)
        assertEquals(4, s.currentDays) // lunes 23 a jueves 26
    }

    // ------------------------------------------------------------ Consistencia y fuerza

    @Test fun `consistencia excluye justificados y hoy pendiente`() {
        val h = habit(today.minusDays(4))
        val logs = done(today.minusDays(4), today.minusDays(3)) + skipped(today.minusDays(2))
        // esperados: -4, -3, -1 (hoy pendiente, -2 justificado) -> 2/3
        val stats = HabitStatsCalculator.compute(h, logs, today)
        assertEquals(2f / 3f, stats.overallRate!!, 0.001f)
    }

    @Test fun `semanal a mitad de semana no penaliza`() {
        val h = habit(LocalDate.of(2026, 11, 23), HabitFrequency.TimesPerWeek(3))
        // Jueves: 4 de 7 días -> esperado 1.71; hecho 2 -> 100 %
        val stats = HabitStatsCalculator.compute(h, done(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 24)), today)
        assertEquals(1f, stats.weekRate!!, 0.001f)
    }

    @Test fun `un fallo aislado apenas baja la fuerza`() {
        val h = habit(today.minusDays(60))
        val all = range(today.minusDays(60), today)
        val perfect = HabitStatsCalculator.compute(h, done(*all), today).strength
        val oneMiss = HabitStatsCalculator.compute(h, done(*all.filter { it != today.minusDays(10) }.toTypedArray()), today).strength
        assertTrue(perfect >= 90)
        assertTrue(perfect - oneMiss in 1..6)
    }

    @Test fun `habito futuro no tiene estadisticas`() {
        val stats = HabitStatsCalculator.compute(habit(today.plusDays(3)), emptyList(), today)
        assertEquals(false, stats.trajectory.started)
        assertEquals(0, stats.streak.currentDays)
        assertNull(stats.overallRate)
    }

    @Test fun `trayectoria en meses y dias`() {
        val t = HabitStatsCalculator.trajectory(LocalDate.of(2026, 8, 14), today)
        assertEquals(3, t.period.months)
        assertEquals(12, t.period.days)
    }

    // ------------------------------------------------------------ Hitos y progreso

    @Test fun `hitos alcanzados y siguiente`() {
        assertEquals(listOf(MilestoneType.DAYS_7, MilestoneType.DAYS_21), MilestoneRules.reached(25))
        assertEquals(MilestoneType.DAYS_30, MilestoneRules.next(25))
        assertNull(MilestoneRules.next(400))
    }

    @Test fun `heatmap global y evolucion mensual`() {
        val h = habit(today.minusDays(6))
        val history = HabitHistory(h, done(*range(today.minusDays(6), today.minusDays(4))))
        val cells = ProgressCalculator.globalHeatmap(listOf(history), today.minusDays(6), today)
        assertEquals(7, cells.size)
        assertEquals(1f, cells.first().level)
        assertEquals(0f, cells[4].level)
        assertNull(cells.last().level) // hoy pendiente, nada esperado aún
        val evolution = ProgressCalculator.monthlyEvolution(listOf(history), today, 6)
        assertEquals(6, evolution.size)
        assertNull(evolution.first().rate)
        assertEquals(0.5f, evolution.last().rate!!, 0.001f) // 3 de 6
    }
}
