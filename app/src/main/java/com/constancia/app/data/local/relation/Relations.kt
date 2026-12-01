package com.constancia.app.data.local.relation

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.MilestoneEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity
import java.time.LocalDate

/** Detalle de hábito: historial completo para calendario, rachas y trayectoria. */
data class HabitWithLogs(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habit_id")
    val logs: List<HabitLogEntity>,
)

/** Editor de hábito y reprogramación de alarmas. */
data class HabitWithReminders(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habit_id")
    val reminders: List<ReminderEntity>,
)

/** Pestaña Progreso: hábito + hitos desbloqueados. */
data class HabitWithMilestones(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habit_id")
    val milestones: List<MilestoneEntity>,
)

data class TaskWithSubtasks(
    @Embedded val task: TaskEntity,
    @Relation(parentColumn = "id", entityColumn = "task_id")
    val subtasks: List<SubtaskEntity>,
)

/** Proyección agregada para el heatmap global: nº de hábitos cumplidos por día. */
data class DailyCompletionCount(
    val date: LocalDate,
    @ColumnInfo(name = "count") val count: Int,
)
