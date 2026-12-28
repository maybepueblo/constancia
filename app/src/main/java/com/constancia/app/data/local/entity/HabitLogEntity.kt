package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.constancia.app.domain.model.LogStatus
import java.time.Instant
import java.time.LocalDate

/**
 * Un registro por hábito y día (índice único habit_id + date).
 * La ausencia de fila en un día programado = no cumplido. Así el log es la única fuente de verdad
 * del historial y las rachas/consistencias se derivan siempre de aquí (nunca se almacenan).
 */
@Entity(
    tableName = "habit_logs",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        // Cubre también la FK (habit_id es la primera columna).
        Index(value = ["habit_id", "date"], unique = true),
        // Consultas globales por día/rango: pantalla Hoy y heatmap.
        Index(value = ["date"]),
    ],
)
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "habit_id")
    val habitId: Long,

    /** Día civil al que se imputa el registro (permite corregir días pasados). */
    val date: LocalDate,

    @ColumnInfo(defaultValue = "DONE")
    val status: LogStatus = LogStatus.DONE,

    /** Nota opcional: sensaciones, métricas, contexto. */
    val note: String? = null,

    /** Momento real en que se registró (auditoría; puede ser distinto de `date`). */
    @ColumnInfo(name = "logged_at")
    val loggedAt: Instant,

    /** Unidades o minutos hechos (solo hábitos con cantidad o tiempo). */
    val amount: Int? = null,
)
