package com.constancia.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

object RepeatSchedule {
    /**
     * Siguiente fecha de una tarea que se repite, siempre posterior a [today]: si se completa con
     * retraso no se generan de golpe todas las que se quedaron atrás.
     *
     * @param base fecha original de la tarea (sin contar aplazamientos).
     * @param anchorDay día del mes elegido al principio: una tarea del 31 cae el 28 en febrero y
     *  vuelve al 31 en marzo.
     */
    fun next(rule: RepeatRule, base: LocalDate, today: LocalDate, anchorDay: Int = base.dayOfMonth): LocalDate {
        val floor = maxOf(base, today)
        return when (rule) {
            RepeatRule.DAILY -> floor.plusDays(1)
            RepeatRule.WEEKDAYS -> {
                var d = floor.plusDays(1)
                while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
                d
            }
            RepeatRule.WEEKLY -> {
                var d = base.plusWeeks(1)
                while (!d.isAfter(floor)) d = d.plusWeeks(1)
                d
            }
            RepeatRule.MONTHLY -> monthly(YearMonth.from(base), 1, anchorDay, floor)
            RepeatRule.YEARLY -> monthly(YearMonth.from(base), 12, anchorDay, floor)
        }
    }

    private fun monthly(start: YearMonth, step: Long, anchorDay: Int, floor: LocalDate): LocalDate {
        var month = start.plusMonths(step)
        while (true) {
            val d = month.atDay(minOf(anchorDay, month.lengthOfMonth()))
            if (d.isAfter(floor)) return d
            month = month.plusMonths(step)
        }
    }
}
