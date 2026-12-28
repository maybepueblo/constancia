package com.constancia.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NoDrinks
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SmokeFree
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector

/** Iconos disponibles para hábitos. La clave es lo que se persiste (estable entre versiones). */
object HabitIcons {
    const val DEFAULT_KEY = "check_circle"

    val all: List<Pair<String, ImageVector>> = listOf(
        DEFAULT_KEY to Icons.Filled.CheckCircle,
        "fitness_center" to Icons.Filled.FitnessCenter,
        "pool" to Icons.Filled.Pool,
        "self_improvement" to Icons.Filled.SelfImprovement,
        "local_library" to Icons.Filled.LocalLibrary,
        "school" to Icons.Filled.School,
        "water_drop" to Icons.Filled.WaterDrop,
        "restaurant" to Icons.Filled.Restaurant,
        "bedtime" to Icons.Filled.Bedtime,
        "spa" to Icons.Filled.Spa,
        "smoke_free" to Icons.Filled.SmokeFree,
        "code" to Icons.Filled.Code,
        "music_note" to Icons.Filled.MusicNote,
        "brush" to Icons.Filled.Brush,
        "savings" to Icons.Filled.Savings,
        "favorite" to Icons.Filled.Favorite,
        "pets" to Icons.Filled.Pets,
        "local_florist" to Icons.Filled.LocalFlorist,
        "medication" to Icons.Filled.Medication,
        "cleaning_services" to Icons.Filled.CleaningServices,
        "translate" to Icons.Filled.Translate,
        "edit_note" to Icons.Filled.EditNote,
        "smartphone" to Icons.Filled.Smartphone,
        "no_drinks" to Icons.Filled.NoDrinks,
        "fastfood" to Icons.Filled.Fastfood,
        "wb_sunny" to Icons.Filled.WbSunny,
    )

    private val byKey = all.toMap()

    fun get(key: String): ImageVector = byKey[key] ?: Icons.Filled.CheckCircle
}

/** Colores identificativos (ARGB). Funcionan sobre fondos claros y oscuros. */
object HabitColors {
    val all: List<Int> = listOf(
        0xFF00897B, 0xFF43A047, 0xFF1E88E5, 0xFF5E35B1, 0xFFD81B60,
        0xFFE53935, 0xFFFB8C00, 0xFFF9A825, 0xFF6D4C41, 0xFF546E7A,
    ).map { it.toInt() }

    val DEFAULT: Int = all.first()
}
