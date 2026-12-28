package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JournalEntry
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.Pattern
import com.constancia.app.domain.stats.PatternsCalculator
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.WeeklySummaryCalculator
import com.constancia.app.domain.usecase.today.ObserveDayOverviewUseCase
import com.constancia.app.notification.WeeklySummaryAlarm
import com.constancia.app.timer.TimerState
import com.constancia.app.ui.components.formatCountdown
import com.constancia.app.ui.journal.JournalSearch
import com.constancia.app.ui.mountain.MountainPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class InsightsTest {
    private val today = LocalDate.of(2026, 12, 28) // lunes
    private val start = today.minusWeeks(12)

    private fun habit(id: Long, kind: HabitKind = HabitKind.CHECK, from: LocalDate = start, f: HabitFrequency = HabitFrequency.Daily) =
        Habit(id, "H$id", iconKey = "x", colorArgb = 0, startDate = from, frequency = f, kind = kind)

    private fun history(h: Habit, done: (LocalDate) -> Boolean) = HabitHistory(
        h,
        generateSequence(h.startDate) { it.plusDays(1) }.takeWhile { it.isBefore(today) }.filter(done)
            .map { HabitLog(h.id, it, LogStatus.DONE, null) }.toList(),
    )

    // ------------------------------------------------------------------ A evitar

    @Test fun `los dias limpios se cuentan solos y la recaida los pone a cero`() {
        val h = habit(1, HabitKind.AVOID, today.minusDays(10))
        val clean = HabitStatsCalculator.compute(HabitHistory(h, emptyList()), today)
        assertEquals(10, clean.streak.currentDays) // hoy aún no ha acabado
        assertEquals(1f, clean.overallRate)
        val relapse = HabitHistory(h, listOf(HabitLog(1, today.minusDays(4), LogStatus.RELAPSED, null)))
        val stats = HabitStatsCalculator.compute(relapse, today)
        assertEquals(3, stats.streak.currentDays)
        assertEquals(6, stats.streak.bestDays)
        assertEquals(0.9f, stats.overallRate!!, 0.001f)
        val now = HabitHistory(h, listOf(HabitLog(1, today, LogStatus.RELAPSED, null)))
        assertEquals(0, HabitStatsCalculator.compute(now, today).streak.currentDays)
    }

    @Test fun `en Inicio lo que se evita se ve pero no se exige`() {
        val items = ObserveDayOverviewUseCase.items(listOf(HabitHistory(habit(1, HabitKind.AVOID), emptyList())), today, today)
        assertEquals(1, items.size)
        assertEquals(false, items.single().countsTowardsDay)
        assertEquals(84, items.single().streakDays)
    }

    // ------------------------------------------------------------------ Resumen

    @Test fun `resumen compara con la semana anterior`() {
        val monday = today.minusWeeks(1)
        val good = history(habit(1)) { true }
        val bad = history(habit(2)) { it < monday || it < monday.plusDays(2) }
        val s = WeeklySummaryCalculator.compute(listOf(good, bad), monday, today)
        assertEquals(9f / 14, s.rate!!, 0.001f)
        assertEquals(-36, s.changePoints)
        assertEquals(2, s.completeDays)
        assertEquals(9, s.completions)
        assertEquals("H1", s.best?.habit?.name)
        assertEquals("H2", s.worst?.habit?.name)
    }

    @Test fun `resumen de una semana sin nada no inventa porcentajes`() {
        val s = WeeklySummaryCalculator.compute(listOf(history(habit(1, from = today)) { true }), today.minusWeeks(1), today)
        assertNull(s.rate)
        assertNull(s.changePoints)
        assertNull(s.worst)
    }

    @Test fun `una semana solo de habitos a evitar cuenta sus siete dias`() {
        val days = GlobalStreakCalculator.week(listOf(HabitHistory(habit(1, HabitKind.AVOID), emptyList())), today.minusWeeks(1), today)
        assertEquals(List(7) { DayState.COMPLETE }, days)
    }

    // ------------------------------------------------------------------ Patrones

    @Test fun `detecta el dia flojo`() {
        val found = PatternsCalculator.compute(listOf(history(habit(1)) { it.dayOfWeek != DayOfWeek.THURSDAY }), today)
        val weak = found.filterIsInstance<Pattern.WeakDay>().single()
        assertEquals(DayOfWeek.THURSDAY, weak.day)
        assertNull(weak.habit) // no se repite lo mismo para el único hábito
        assertEquals(0, weak.rate)
    }

    @Test fun `detecta habitos que van juntos, una vez por pareja`() {
        val trained = { d: LocalDate -> d.toEpochDay() % 2 == 0L }
        val found = PatternsCalculator.compute(
            listOf(history(habit(1), trained), history(habit(2)) { trained(it) || it.toEpochDay() % 5 == 0L }), today,
        )
        val pair = found.filterIsInstance<Pattern.Together>().single()
        assertTrue(pair.with >= pair.without + 30)
    }

    @Test fun `con pocos datos o al azar parejo no dice nada`() {
        assertTrue(PatternsCalculator.compute(listOf(history(habit(1, from = today.minusDays(10))) { it.dayOfWeek != DayOfWeek.THURSDAY }), today).isEmpty())
        assertTrue(PatternsCalculator.compute(listOf(history(habit(1)) { true }, history(habit(2)) { true }), today).isEmpty())
        assertTrue(PatternsCalculator.compute(emptyList(), today).isEmpty())
    }

    @Test fun `el azar rara vez parece un patron entre habitos`() {
        val random = Random(7)
        val runs = 200
        val falsePositives = (1..runs).count {
            val all = (1L..4L).map { id -> history(habit(id)) { random.nextFloat() < 0.7f } }
            PatternsCalculator.compute(all, today).any { p -> p is Pattern.Together }
        }
        println("parejas falsas: $falsePositives/$runs")
        assertTrue("$falsePositives/$runs", falsePositives <= runs / 10)
    }

    @Test fun `detecta que un habito va a mas`() {
        val found = PatternsCalculator.compute(listOf(history(habit(1)) { it >= today.minusWeeks(4) }), today)
        val trend = found.filterIsInstance<Pattern.Trend>().single()
        assertEquals(0 to 100, trend.before to trend.now)
    }

    // ------------------------------------------------------------------ Otras piezas

    @Test fun `el diario busca sin tildes ni mayusculas`() {
        fun e(note: String, name: String) = JournalEntry(1, name, "x", 0, today, LogStatus.DONE, note)
        val list = listOf(e("Capítulo tres", "Leer"), e("5 km bajo la lluvia", "Correr"))
        assertEquals(1, JournalSearch.filter(list, "capitulo LEER").size)
        assertEquals(1, JournalSearch.filter(list, "lluvia").size)
        assertEquals(2, JournalSearch.filter(list, "  ").size)
        assertEquals(0, JournalSearch.filter(list, "capitulo correr").size)
    }

    @Test fun `la montana sube siempre y pasa por cada campamento`() {
        val ys = (0..365).map { MountainPath.position(it).y }
        assertTrue(ys.zipWithNext().all { (a, b) -> b < a })
        MilestoneType.entries.forEachIndexed { i, m ->
            assertEquals(MountainPath.stop(i + 1).y, MountainPath.position(m.thresholdDays).y, 0.001f)
        }
        assertEquals(MountainPath.position(365), MountainPath.position(900))
        assertTrue((0..365).all { MountainPath.position(it).x in 0.15f..0.85f })
    }

    @Test fun `el temporizador aguanta pausas y se guarda bien`() {
        val t = TimerState(3, today, 600_000, 120_000, 1_000_000)
        assertEquals(t, TimerState.decode(t.encode()))
        assertEquals(t.copy(runningSinceMs = null), TimerState.decode(t.copy(runningSinceMs = null).encode()))
        assertEquals(1_480_000L, t.endsAt())
        assertEquals(180_000L, t.elapsed(1_060_000))
        assertEquals(600_000L, t.elapsed(9_000_000)) // no pasa del objetivo
        assertEquals(120_000L, t.elapsed(500_000)) // reloj atrasado
        assertNull(TimerState.decode("basura"))
        assertEquals("10:00", formatCountdown(600_000))
        assertEquals("0:01", formatCountdown(1))
        assertEquals("1:05:00", formatCountdown(3_900_000))
    }

    @Test fun `el resumen llega el domingo a las ocho`() {
        val zone = ZoneId.of("Europe/Madrid")
        fun next(t: String) = WeeklySummaryAlarm.next(LocalDateTime.parse(t).atZone(zone)).toLocalDateTime().toString()
        assertEquals("2027-01-03T20:00", next("2026-12-28T10:00"))
        assertEquals("2027-01-03T20:00", next("2027-01-03T19:59"))
        assertEquals("2027-01-10T20:00", next("2027-01-03T20:00"))
    }
}
