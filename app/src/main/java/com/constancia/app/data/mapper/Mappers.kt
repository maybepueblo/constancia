package com.constancia.app.data.mapper

import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.ScheduleSegment
import com.constancia.app.domain.model.Subtask
import com.constancia.app.domain.model.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

fun HabitEntity.toDomain(): Habit = Habit(
    id = id,
    name = name,
    description = description,
    category = category,
    iconKey = iconKey,
    colorArgb = colorArgb,
    startDate = startDate,
    frequency = frequencyOf(frequencyType, daysOfWeek, timesPerWeek),
    sortOrder = sortOrder,
    archived = archived,
    kind = kind,
    target = targetAmount,
    unit = unit,
    dayPart = dayPart,
)

fun Habit.toEntity(createdAt: Instant, updatedAt: Instant, archivedAt: Instant? = null): HabitEntity {
    val type: FrequencyType
    var days: Set<DayOfWeek> = emptySet()
    var times: Int? = null
    when (val f = frequency) {
        HabitFrequency.Daily -> type = FrequencyType.DAILY
        is HabitFrequency.SpecificDays -> {
            type = FrequencyType.SPECIFIC_DAYS
            days = f.days
        }
        is HabitFrequency.TimesPerWeek -> {
            type = FrequencyType.TIMES_PER_WEEK
            times = f.times
        }
    }
    return HabitEntity(
        id = id,
        name = name.trim(),
        description = description?.trim()?.takeIf { it.isNotEmpty() },
        category = category?.trim()?.takeIf { it.isNotEmpty() },
        iconKey = iconKey,
        colorArgb = colorArgb,
        startDate = startDate,
        frequencyType = type,
        daysOfWeek = days,
        timesPerWeek = times,
        sortOrder = sortOrder,
        archived = archived,
        archivedAt = archivedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        kind = kind,
        targetAmount = if (hasAmount) targetOrOne else null,
        unit = unit?.trim()?.takeIf { it.isNotEmpty() && kind == HabitKind.COUNT },
        dayPart = dayPart,
    )
}

fun HabitLogEntity.toDomain(): HabitLog =
    HabitLog(habitId = habitId, date = date, status = status, note = note, amount = amount)

fun SubtaskEntity.toDomain(): Subtask =
    Subtask(id = id, taskId = taskId, title = title, completed = completed, position = position)

fun TaskWithSubtasks.toDomain(): Task = Task(
    id = task.id,
    title = task.title,
    notes = task.notes,
    dueDate = task.dueDate,
    priority = task.priority,
    completed = task.completed,
    completedAt = task.completedAt,
    autoReschedule = task.autoReschedule,
    rescheduleCount = task.rescheduleCount,
    subtasks = subtasks.sortedBy { it.position }.map { it.toDomain() },
    repeat = task.repeatRule,
)

private fun frequencyOf(type: FrequencyType, days: Set<DayOfWeek>, times: Int?): HabitFrequency = when (type) {
    FrequencyType.DAILY -> HabitFrequency.Daily
    FrequencyType.SPECIFIC_DAYS -> HabitFrequency.SpecificDays(days)
    FrequencyType.TIMES_PER_WEEK -> HabitFrequency.TimesPerWeek(times ?: 1)
}

fun HabitScheduleEntity.toDomain(): ScheduleSegment = ScheduleSegment(
    from = effectiveFrom,
    frequency = if (paused) null else frequencyOf(frequencyType, daysOfWeek, timesPerWeek),
)

/** Fila de historial con la frecuencia actual del hábito. */
fun HabitEntity.scheduleFrom(date: LocalDate, paused: Boolean = false) = HabitScheduleEntity(
    habitId = id,
    effectiveFrom = date,
    frequencyType = frequencyType,
    daysOfWeek = daysOfWeek,
    timesPerWeek = timesPerWeek,
    paused = paused,
)
