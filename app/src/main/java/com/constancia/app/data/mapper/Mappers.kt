package com.constancia.app.data.mapper

import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.relation.TaskWithSubtasks
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.Subtask
import com.constancia.app.domain.model.Task
import java.time.DayOfWeek
import java.time.Instant

fun HabitEntity.toDomain(): Habit = Habit(
    id = id,
    name = name,
    description = description,
    category = category,
    iconKey = iconKey,
    colorArgb = colorArgb,
    startDate = startDate,
    frequency = when (frequencyType) {
        FrequencyType.DAILY -> HabitFrequency.Daily
        FrequencyType.SPECIFIC_DAYS -> HabitFrequency.SpecificDays(daysOfWeek)
        FrequencyType.TIMES_PER_WEEK -> HabitFrequency.TimesPerWeek(timesPerWeek ?: 1)
    },
    sortOrder = sortOrder,
    archived = archived,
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
    )
}

fun HabitLogEntity.toDomain(): HabitLog = HabitLog(habitId = habitId, date = date, status = status, note = note)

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
)
