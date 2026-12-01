package com.constancia.app.domain.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** Valor por defecto de `autoReschedule` al crear tareas. */
    val autoRescheduleByDefault: Boolean = true,
)
