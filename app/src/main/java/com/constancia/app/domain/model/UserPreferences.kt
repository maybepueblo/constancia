package com.constancia.app.domain.model

import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePreset: ThemePreset = ThemePreset.DEFAULT,
    /** Colores del tema "Personalizado" (se usan cuando themePreset == CUSTOM). */
    val customColors: ThemeColors = ThemePreset.DEFAULT.colors!!,
    /** Valor por defecto de `autoReschedule` al crear tareas. */
    val autoRescheduleByDefault: Boolean = true,
    /** Última copia de seguridad exportada en este móvil; null = ninguna. */
    val lastBackupOn: LocalDate? = null,
    /** Aviso del domingo por la tarde con el resumen de la semana. */
    val weeklySummary: Boolean = true,
    /** Pedir huella, cara o PIN al abrir la app. */
    val appLock: Boolean = false,
    val onboardingDone: Boolean = false,
) {
    val dynamicColor: Boolean get() = themePreset == ThemePreset.MATERIAL_YOU

    /** Colores efectivos de las cinco zonas; null = Material You (colores del fondo de pantalla). */
    val themeColors: ThemeColors?
        get() = when (themePreset) {
            ThemePreset.MATERIAL_YOU -> null
            ThemePreset.CUSTOM -> customColors
            else -> themePreset.colors
        }

    /** Colores editables: los efectivos, o los de partida si se usa Material You. */
    val editableColors: ThemeColors get() = themeColors ?: customColors
}
