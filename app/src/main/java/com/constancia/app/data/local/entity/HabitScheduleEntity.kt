package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.constancia.app.domain.model.FrequencyType
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Cambio de frecuencia (o pausa por archivado) de un hábito a partir de un día.
 * Solo hay filas si el hábito ha cambiado alguna vez; sin filas, la frecuencia de `habits` vale
 * para todo su historial. Un día anterior a la primera fila usa la regla de la primera fila.
 *
 * Sin `defaultValue` a propósito: la tabla se crea en MIGRATION_1_2 y debe coincidir exactamente.
 */
@Entity(
    tableName = "habit_schedules",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["habit_id", "effective_from"], unique = true)],
)
data class HabitScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "habit_id")
    val habitId: Long,

    @ColumnInfo(name = "effective_from")
    val effectiveFrom: LocalDate,

    @ColumnInfo(name = "frequency_type")
    val frequencyType: FrequencyType,

    @ColumnInfo(name = "days_of_week")
    val daysOfWeek: Set<DayOfWeek>,

    @ColumnInfo(name = "times_per_week")
    val timesPerWeek: Int?,

    /** true = archivado desde ese día: no se exige. */
    val paused: Boolean,
)
