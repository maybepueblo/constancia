package com.constancia.app.data.local.db

import androidx.room.TypeConverter
import com.constancia.app.core.time.DayOfWeekMask
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Conversores java.time <-> SQLite (minSdk 26: java.time nativo, sin desugaring).
 *
 * - LocalDate -> epochDay (Long): ordenable y comparable en SQL (BETWEEN, <, >=). Sin zona horaria:
 *   un "día de hábito" es un día civil del usuario, no un instante.
 * - LocalTime -> segundo del día (Int).
 * - Instant   -> epoch millis (Long): marcas de auditoría (creación, completado).
 * - Set<DayOfWeek> -> máscara de bits (Int).
 * - TaskPriority -> nivel (Int), para `ORDER BY priority DESC`.
 */
class Converters {

    @TypeConverter
    fun localDateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun localTimeToSecondOfDay(time: LocalTime?): Int? = time?.toSecondOfDay()

    @TypeConverter
    fun secondOfDayToLocalTime(value: Int?): LocalTime? = value?.let { LocalTime.ofSecondOfDay(it.toLong()) }

    @TypeConverter
    fun instantToEpochMilli(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun daysOfWeekToMask(days: Set<DayOfWeek>): Int = DayOfWeekMask.toMask(days)

    @TypeConverter
    fun maskToDaysOfWeek(mask: Int): Set<DayOfWeek> = DayOfWeekMask.fromMask(mask)

    @TypeConverter
    fun priorityToLevel(priority: TaskPriority): Int = priority.level

    @TypeConverter
    fun levelToPriority(level: Int): TaskPriority = TaskPriority.fromLevel(level)

    // Enums por nombre, explícitos para que también se apliquen a parámetros de @Query.
    @TypeConverter
    fun logStatusToName(status: LogStatus): String = status.name

    @TypeConverter
    fun nameToLogStatus(name: String): LogStatus = LogStatus.valueOf(name)

    @TypeConverter
    fun frequencyToName(type: FrequencyType): String = type.name

    @TypeConverter
    fun nameToFrequency(name: String): FrequencyType = FrequencyType.valueOf(name)

    @TypeConverter
    fun milestoneToName(type: MilestoneType): String = type.name

    @TypeConverter
    fun nameToMilestone(name: String): MilestoneType = MilestoneType.valueOf(name)

    @TypeConverter
    fun kindToName(kind: HabitKind): String = kind.name

    @TypeConverter
    fun nameToKind(name: String): HabitKind = HabitKind.valueOf(name)

    @TypeConverter
    fun dayPartToName(part: DayPart): String = part.name

    @TypeConverter
    fun nameToDayPart(name: String): DayPart = DayPart.valueOf(name)

    @TypeConverter
    fun repeatToName(rule: RepeatRule?): String? = rule?.name

    @TypeConverter
    fun nameToRepeat(name: String?): RepeatRule? = name?.let(RepeatRule::valueOf)
}
