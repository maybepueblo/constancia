package com.constancia.app.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Fuente única de "ahora" y "hoy". Inyectable para que los tests sean deterministas.
 * Nota: LocalDate.ofInstant es API 34+, por eso se usa atZone().toLocalDate() (minSdk 26).
 */
interface TimeProvider {
    fun now(): Instant
    fun zone(): ZoneId
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()

    /** Inicio del día [date] en la zona del usuario (incluido). */
    fun startOfDay(date: LocalDate): Instant = date.atStartOfDay(zone()).toInstant()

    /** Inicio del día siguiente a [date] (excluido). */
    fun endOfDay(date: LocalDate): Instant = date.plusDays(1).atStartOfDay(zone()).toInstant()
}

class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
