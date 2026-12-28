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
    val kind: HabitKind = HabitKind.CHECK,
    /** Objetivo diario: unidades (COUNT) o minutos (TIME). null en los demás. */
    val target: Int? = null,
    /** Qué se cuenta: "vasos", "páginas". Solo COUNT. */
    val unit: String? = null,
    val dayPart: DayPart = DayPart.ANY,
) {
    val hasAmount: Boolean get() = kind == HabitKind.COUNT || kind == HabitKind.TIME
    val targetOrOne: Int get() = (target ?: 1).coerceAtLeast(1)

    companion object {
        const val MAX_TARGET = 100_000
        const val MAX_MINUTES = 24 * 60
    }
}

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

/**
 * Cambio de frecuencia que rige desde [from]. [frequency] = null significa en pausa (archivado):
 * esos días no se exigen, pero la racha termina.
 */
data class ScheduleSegment(val from: LocalDate, val frequency: HabitFrequency?)

data class HabitLog(
    val habitId: Long,
    val date: LocalDate,
    val status: LogStatus,
    val note: String?,
    /** Unidades o minutos hechos ese día (solo hábitos con cantidad o tiempo). */
    val amount: Int? = null,
)

/** Nota de un día, con el hábito al que pertenece (Diario). */
data class JournalEntry(
    val habitId: Long,
    val habitName: String,
    val iconKey: String,
    val colorArgb: Int,
    val date: LocalDate,
    val status: LogStatus,
    val note: String,
)

/** Regla de negocio de los días justificados (ver LogStatus.SKIPPED). */
object JustificationPolicy {
    /** Máximo de días justificados por hábito y mes natural. */
    const val MAX_PER_MONTH = 2
}
