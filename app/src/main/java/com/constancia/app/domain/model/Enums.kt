package com.constancia.app.domain.model

/**
 * Enums de dominio (Kotlin puro, sin dependencias de Android).
 * Las entidades de Room los reutilizan directamente para evitar duplicar tipos:
 * la capa `data` depende de `domain`, nunca al revés.
 *
 * IMPORTANTE: Room persiste todos estos enums (salvo TaskPriority) por su `name`.
 * No renombres constantes sin una migración (hay queries que usan los literales).
 */
enum class FrequencyType {
    /** Todos los días. */
    DAILY,

    /** Solo los días de la semana marcados en `HabitEntity.daysOfWeek`. */
    SPECIFIC_DAYS,

    /** X veces por semana (lunes-domingo), cualquier día. Ver `HabitEntity.timesPerWeek`. */
    TIMES_PER_WEEK,
}

enum class LogStatus {
    /** Hábito cumplido ese día. */
    DONE,

    /**
     * Día justificado (enfermedad, viaje...). No cuenta como cumplido ni como fallo:
     * se excluye del denominador de consistencia y NO rompe la racha.
     * Es la pieza clave para "no penalizar excesivamente un fallo puntual".
     */
    SKIPPED,

    /** Hábito con cantidad o tiempo empezado sin llegar al objetivo. Cuenta como no cumplido. */
    PARTIAL,

    /** Recaída en un hábito a evitar. */
    RELAPSED,
}

enum class HabitKind {
    /** Sí o no: hecho en un toque. */
    CHECK,

    /** Con cantidad: 8 vasos, 20 páginas. Se cumple al llegar al objetivo. */
    COUNT,

    /** Con tiempo: el objetivo son minutos y se puede cronometrar. */
    TIME,

    /** A evitar: cada día sin recaída es un día cumplido; solo se anota la recaída. */
    AVOID,
}

/** Momento del día, para agrupar Inicio en rutinas. */
enum class DayPart { MORNING, AFTERNOON, NIGHT, ANY }

enum class RepeatRule { DAILY, WEEKDAYS, WEEKLY, MONTHLY, YEARLY }

/** Se persiste como Int (ver Converters) para poder ordenar por prioridad en SQL. */
enum class TaskPriority(val level: Int) {
    LOW(0),
    MEDIUM(1),
    HIGH(2);

    companion object {
        fun fromLevel(level: Int): TaskPriority = entries.firstOrNull { it.level == level } ?: MEDIUM
    }
}

/**
 * Hitos automáticos, desbloqueados cuando la RACHA ACTUAL alcanza el umbral.
 * La racha se mide en días naturales transcurridos desde su inicio (no en nº de ocurrencias),
 * para que un hábito de días concretos o semanal también llegue a "30 días" en 30 días reales.
 */
enum class MilestoneType(val thresholdDays: Int) {
    DAYS_7(7),
    DAYS_21(21),
    DAYS_30(30),
    DAYS_90(90),
    MONTHS_6(180),
    YEAR_1(365),
}
