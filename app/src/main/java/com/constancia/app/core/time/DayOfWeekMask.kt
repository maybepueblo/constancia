package com.constancia.app.core.time

import java.time.DayOfWeek

/**
 * Representación de un conjunto de días de la semana como máscara de bits (lunes = bit 0).
 * Se guarda como INTEGER en SQLite, lo que permite filtrar en SQL con `(days_of_week & :dayBit) != 0`.
 */
object DayOfWeekMask {
    const val ALL: Int = 0b111_1111

    fun bitOf(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun toMask(days: Set<DayOfWeek>): Int = days.fold(0) { acc, day -> acc or bitOf(day) }

    fun fromMask(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filterTo(mutableSetOf()) { mask and bitOf(it) != 0 }

    fun contains(mask: Int, day: DayOfWeek): Boolean = mask and bitOf(day) != 0
}
