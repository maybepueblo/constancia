package com.constancia.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

data class Habit(
    val id: Long = 0,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val iconKey: String,
    val colorArgb: Int,
    val startDate: LocalDate,
    val frequency: HabitFrequency,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
)

sealed interface HabitFrequency {
    data object Daily : HabitFrequency
    data class SpecificDays(val days: Set<DayOfWeek>) : HabitFrequency
    data class TimesPerWeek(val times: Int) : HabitFrequency

    fun isScheduledOn(day: DayOfWeek): Boolean = when (this) {
        Daily -> true
        is SpecificDays -> day in days
        is TimesPerWeek -> true
    }

    companion object {
        const val MAX_TIMES_PER_WEEK = 6 // 7 equivale a "diaria"
    }
}

data class HabitLog(
    val habitId: Long,
    val date: LocalDate,
    val status: LogStatus,
    val note: String?,
)

/** Regla de negocio de los días justificados (ver LogStatus.SKIPPED). */
object JustificationPolicy {
    /** Máximo de días justificados por hábito y mes natural. */
    const val MAX_PER_MONTH = 2
}
