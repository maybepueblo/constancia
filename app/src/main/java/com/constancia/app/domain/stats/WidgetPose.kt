package com.constancia.app.domain.stats

/** Postura de Sísifo en el widget. */
enum class WidgetPose {
    /** Sin racha activa: saluda, sin roca. */
    WAVING,

    /** Racha activa y hoy aún pendiente: empuja la roca a mitad de cuesta. */
    PUSHING,

    /** Hoy completado (o día de descanso con racha activa): la roca en la cima. */
    SUMMIT,
}

fun GlobalStreak.widgetPose(): WidgetPose = when {
    !hasHabits || currentDays == 0 -> WidgetPose.WAVING
    todayState == DayState.PENDING -> WidgetPose.PUSHING
    else -> WidgetPose.SUMMIT
}
