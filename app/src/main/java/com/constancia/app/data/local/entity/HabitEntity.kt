package com.constancia.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "habits",
    indices = [
        Index(value = ["archived", "sort_order"]),
        Index(value = ["category"]),
    ],
)
data class HabitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val name: String,

    val description: String? = null,

    /** Etiqueta libre (ej. "Salud", "Estudio"). Se agrupa con SELECT DISTINCT. */
    val category: String? = null,

    /** Clave estable de Material Icons (ej. "fitness_center"); se resuelve a ImageVector en la UI. */
    @ColumnInfo(name = "icon_key")
    val iconKey: String,

    /** Color identificativo en ARGB. Con Dynamic Color se usa solo como acento del hábito. */
    @ColumnInfo(name = "color_argb")
    val colorArgb: Int,

    /** Base del "contador de trayectoria" ("Activo desde hace 45 días"). */
    @ColumnInfo(name = "start_date")
    val startDate: LocalDate,

    @ColumnInfo(name = "frequency_type")
    val frequencyType: FrequencyType,

    /** Solo relevante si frequencyType == SPECIFIC_DAYS. Persistido como máscara de bits. */
    @ColumnInfo(name = "days_of_week", defaultValue = "0")
    val daysOfWeek: Set<DayOfWeek> = emptySet(),

    /** Solo relevante si frequencyType == TIMES_PER_WEEK (1..7). */
    @ColumnInfo(name = "times_per_week")
    val timesPerWeek: Int? = null,

    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0,

    /** Archivar en lugar de borrar: conserva el historial y los hitos. */
    @ColumnInfo(defaultValue = "0")
    val archived: Boolean = false,

    @ColumnInfo(name = "archived_at")
    val archivedAt: Instant? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Instant,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Instant,

    @ColumnInfo(defaultValue = "CHECK")
    val kind: HabitKind = HabitKind.CHECK,

    /** Objetivo diario: unidades (COUNT) o minutos (TIME). */
    @ColumnInfo(name = "target_amount")
    val targetAmount: Int? = null,

    val unit: String? = null,

    @ColumnInfo(name = "day_part", defaultValue = "ANY")
    val dayPart: DayPart = DayPart.ANY,
)
