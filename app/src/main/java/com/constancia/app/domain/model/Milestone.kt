package com.constancia.app.domain.model

import java.time.LocalDate

data class Milestone(
    val id: Long,
    val habitId: Long,
    val type: MilestoneType,
    val achievedOn: LocalDate,
    val celebrated: Boolean,
)

/** Hito pendiente de celebrar, con el hábito al que pertenece. */
data class MilestoneCelebration(
    val habit: Habit,
    /** El hito más alto de los pendientes de ese hábito (los menores se celebran con él). */
    val milestone: Milestone,
    val pendingIds: List<Long>,
)
