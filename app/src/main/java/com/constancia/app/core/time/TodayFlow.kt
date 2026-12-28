package com.constancia.app.core.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate

/**
 * "Hoy" en vivo: emite al instante y cada vez que cambia el día, con la pantalla abierta.
 * Comprueba como mucho cada minuto, porque un delay largo no avanza con el móvil dormido y así
 * también se detectan los cambios manuales de hora o de zona.
 */
fun TimeProvider.observeToday(): Flow<LocalDate> = flow {
    while (true) {
        val today = today()
        emit(today)
        val untilMidnight = Duration.between(now(), endOfDay(today)).toMillis()
        delay(untilMidnight.coerceIn(500L, 60_000L))
    }
}.distinctUntilChanged()
