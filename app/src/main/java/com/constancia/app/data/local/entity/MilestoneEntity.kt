package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.constancia.app.domain.model.MilestoneType
import java.time.LocalDate

/**
 * Hito desbloqueado. A diferencia de rachas/consistencia (siempre derivadas de los logs),
 * los hitos se persisten: un logro conseguido no se "pierde" aunque luego se rompa la racha,
 * y `celebrated` evita repetir la animación de celebración.
 */
@Entity(
    tableName = "milestones",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["habit_id", "type"], unique = true)],
)
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "habit_id")
    val habitId: Long,

    val type: MilestoneType,

    @ColumnInfo(name = "achieved_on")
    val achievedOn: LocalDate,

    @ColumnInfo(defaultValue = "0")
    val celebrated: Boolean = false,
)
