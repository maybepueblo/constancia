package com.constancia.app.data.local.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity

/** Detalle de hábito: historial completo para calendario, rachas y trayectoria. */
data class HabitWithLogs(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habit_id")
    val logs: List<HabitLogEntity>,
    @Relation(parentColumn = "id", entityColumn = "habit_id")
    val schedules: List<HabitScheduleEntity>,
)

data class TaskWithSubtasks(
    @Embedded val task: TaskEntity,
    @Relation(parentColumn = "id", entityColumn = "task_id")
    val subtasks: List<SubtaskEntity>,
)
