package com.constancia.app.data.backup

import com.constancia.app.core.time.DayOfWeekMask
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.entity.MilestoneEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Formato de copia v3 (las v1 y v2 se siguen pudiendo restaurar). Fechas en ISO-8601 (legibles y
 * estables), días de la semana como máscara, enums por nombre. Los ids se conservan para mantener las relaciones.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: String,
    val appVersion: String = "",
    val habits: List<HabitDto> = emptyList(),
    val logs: List<LogDto> = emptyList(),
    val tasks: List<TaskDto> = emptyList(),
    val subtasks: List<SubtaskDto> = emptyList(),
    val reminders: List<ReminderDto> = emptyList(),
    val milestones: List<MilestoneDto> = emptyList(),
    val preferences: PreferencesDto? = null,
    /** Desde la v2: cambios de frecuencia y pausas. */
    val schedules: List<ScheduleDto> = emptyList(),
) {
    companion object {
        const val FORMAT = "constancia-backup"
        const val VERSION = 3
    }
}

@Serializable
data class HabitDto(
    val id: Long,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val iconKey: String,
    val colorArgb: Int,
    val startDate: String,
    val frequencyType: String,
    val daysOfWeekMask: Int = 0,
    val timesPerWeek: Int? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val archivedAt: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val kind: String = "CHECK",
    val target: Int? = null,
    val unit: String? = null,
    val dayPart: String = "ANY",
)

@Serializable
data class LogDto(
    val habitId: Long,
    val date: String,
    val status: String,
    val note: String? = null,
    val loggedAt: String,
    val amount: Int? = null,
)

@Serializable
data class ScheduleDto(
    val habitId: Long,
    val from: String,
    val frequencyType: String,
    val daysOfWeekMask: Int = 0,
    val timesPerWeek: Int? = null,
    val paused: Boolean = false,
)

@Serializable
data class TaskDto(
    val id: Long,
    val title: String,
    val notes: String? = null,
    val dueDate: String? = null,
    val priority: Int = 1,
    val completed: Boolean = false,
    val completedAt: String? = null,
    val autoReschedule: Boolean = true,
    val originalDueDate: String? = null,
    val rescheduleCount: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: String,
    val updatedAt: String,
    val repeat: String? = null,
    val repeatDay: Int? = null,
    val nextTaskId: Long? = null,
)

@Serializable
data class SubtaskDto(
    val id: Long,
    val taskId: Long,
    val title: String,
    val completed: Boolean = false,
    val position: Int = 0,
)

@Serializable
data class ReminderDto(
    val id: Long,
    val habitId: Long? = null,
    val taskId: Long? = null,
    val time: String,
    val daysOfWeekMask: Int = DayOfWeekMask.ALL,
    val enabled: Boolean = true,
    val createdAt: String,
)

@Serializable
data class MilestoneDto(
    val habitId: Long,
    val type: String,
    val achievedOn: String,
    val celebrated: Boolean = true,
)

@Serializable
data class PreferencesDto(
    val themeMode: String = "SYSTEM",
    /** Solo para copias antiguas (antes de los temas). */
    val dynamicColor: Boolean = false,
    val autoRescheduleByDefault: Boolean = true,
    val themePreset: String? = null,
    val themeColors: List<Int>? = null,
    val weeklySummary: Boolean = true,
)

// ------------------------------------------------------------------ Entidad -> DTO

fun HabitEntity.toDto() = HabitDto(
    id = id, name = name, description = description, category = category, iconKey = iconKey,
    colorArgb = colorArgb, startDate = startDate.toString(), frequencyType = frequencyType.name,
    daysOfWeekMask = DayOfWeekMask.toMask(daysOfWeek), timesPerWeek = timesPerWeek, sortOrder = sortOrder,
    archived = archived, archivedAt = archivedAt?.toString(), createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(), kind = kind.name, target = targetAmount, unit = unit, dayPart = dayPart.name,
)

fun HabitLogEntity.toDto() = LogDto(habitId, date.toString(), status.name, note, loggedAt.toString(), amount)

fun HabitScheduleEntity.toDto() = ScheduleDto(
    habitId, effectiveFrom.toString(), frequencyType.name, DayOfWeekMask.toMask(daysOfWeek), timesPerWeek, paused,
)

fun TaskEntity.toDto() = TaskDto(
    id = id, title = title, notes = notes, dueDate = dueDate?.toString(), priority = priority.level,
    completed = completed, completedAt = completedAt?.toString(), autoReschedule = autoReschedule,
    originalDueDate = originalDueDate?.toString(), rescheduleCount = rescheduleCount, sortOrder = sortOrder,
    createdAt = createdAt.toString(), updatedAt = updatedAt.toString(), repeat = repeatRule?.name,
    repeatDay = repeatDay, nextTaskId = nextTaskId,
)

fun SubtaskEntity.toDto() = SubtaskDto(id, taskId, title, completed, position)

fun ReminderEntity.toDto() = ReminderDto(
    id = id, habitId = habitId, taskId = taskId, time = time.toString(),
    daysOfWeekMask = DayOfWeekMask.toMask(daysOfWeek), enabled = enabled, createdAt = createdAt.toString(),
)

fun MilestoneEntity.toDto() = MilestoneDto(habitId, type.name, achievedOn.toString(), celebrated)

// ------------------------------------------------------------------ DTO -> Entidad

fun HabitDto.toEntity() = HabitEntity(
    id = id, name = name, description = description, category = category, iconKey = iconKey,
    colorArgb = colorArgb, startDate = LocalDate.parse(startDate),
    frequencyType = FrequencyType.valueOf(frequencyType), daysOfWeek = DayOfWeekMask.fromMask(daysOfWeekMask),
    timesPerWeek = timesPerWeek, sortOrder = sortOrder, archived = archived,
    archivedAt = archivedAt?.let(Instant::parse), createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt), kind = HabitKind.valueOf(kind), targetAmount = target, unit = unit,
    dayPart = DayPart.valueOf(dayPart),
)

fun LogDto.toEntity() = HabitLogEntity(
    habitId = habitId, date = LocalDate.parse(date), status = LogStatus.valueOf(status), note = note,
    loggedAt = Instant.parse(loggedAt), amount = amount,
)

fun ScheduleDto.toEntity() = HabitScheduleEntity(
    habitId = habitId, effectiveFrom = LocalDate.parse(from), frequencyType = FrequencyType.valueOf(frequencyType),
    daysOfWeek = DayOfWeekMask.fromMask(daysOfWeekMask), timesPerWeek = timesPerWeek, paused = paused,
)

fun TaskDto.toEntity() = TaskEntity(
    id = id, title = title, notes = notes, dueDate = dueDate?.let(LocalDate::parse),
    priority = TaskPriority.fromLevel(priority), completed = completed, completedAt = completedAt?.let(Instant::parse),
    autoReschedule = autoReschedule, originalDueDate = originalDueDate?.let(LocalDate::parse),
    rescheduleCount = rescheduleCount, sortOrder = sortOrder, createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt), repeatRule = repeat?.let(RepeatRule::valueOf), repeatDay = repeatDay,
    nextTaskId = nextTaskId,
)

fun SubtaskDto.toEntity() = SubtaskEntity(id, taskId, title, completed, position)

fun ReminderDto.toEntity() = ReminderEntity(
    id = id, habitId = habitId, taskId = taskId, time = LocalTime.parse(time),
    daysOfWeek = DayOfWeekMask.fromMask(daysOfWeekMask), enabled = enabled, createdAt = Instant.parse(createdAt),
)

fun MilestoneDto.toEntity() = MilestoneEntity(
    habitId = habitId, type = MilestoneType.valueOf(type), achievedOn = LocalDate.parse(achievedOn),
    celebrated = celebrated,
)
