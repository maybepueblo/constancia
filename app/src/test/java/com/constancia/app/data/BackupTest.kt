package com.constancia.app.data

import com.constancia.app.data.backup.BackupCrypto
import com.constancia.app.data.backup.BackupFile
import com.constancia.app.data.backup.CsvExporter
import com.constancia.app.data.backup.WrongPasswordException
import com.constancia.app.data.backup.toDto
import com.constancia.app.data.backup.toEntity
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipInputStream

class BackupTest {

    private val now = Instant.parse("2026-12-01T15:00:00Z")

    @Test fun `cifrado ida y vuelta`() {
        val plain = "{\"hola\":\"constancia ñ\"}".toByteArray()
        val encrypted = BackupCrypto.encrypt(plain, "secreta".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertArrayEquals(plain, BackupCrypto.decrypt(encrypted, "secreta".toCharArray()))
    }

    @Test fun `contrasena incorrecta se detecta`() {
        val encrypted = BackupCrypto.encrypt("datos".toByteArray(), "buena".toCharArray())
        try {
            BackupCrypto.decrypt(encrypted, "mala".toCharArray())
            fail("Debería fallar")
        } catch (_: WrongPasswordException) {
        }
    }

    @Test fun `archivo manipulado se detecta`() {
        val encrypted = BackupCrypto.encrypt("datos".toByteArray(), "clave".toCharArray())
        encrypted[encrypted.size - 1] = (encrypted.last() + 1).toByte()
        try {
            BackupCrypto.decrypt(encrypted, "clave".toCharArray())
            fail("Debería fallar")
        } catch (_: WrongPasswordException) {
        }
    }

    @Test fun `entidades sobreviven a la copia sin perder datos`() {
        val habit = HabitEntity(
            id = 7, name = "Leer", description = "30 min", category = "Mente", iconKey = "local_library",
            colorArgb = 0xFF1E88E5.toInt(), startDate = LocalDate.of(2026, 3, 1),
            frequencyType = FrequencyType.SPECIFIC_DAYS, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            createdAt = now, updatedAt = now,
        )
        assertEquals(habit, habit.toDto().toEntity())
        val water = habit.copy(kind = HabitKind.COUNT, targetAmount = 8, unit = "vasos", dayPart = DayPart.MORNING)
        assertEquals(water, water.toDto().toEntity())

        val log = HabitLogEntity(habitId = 7, date = LocalDate.of(2026, 11, 30), status = LogStatus.SKIPPED, note = "gripe", loggedAt = now)
        assertEquals(log, log.toDto().toEntity())
        val partial = log.copy(status = LogStatus.PARTIAL, amount = 3)
        assertEquals(partial, partial.toDto().toEntity())

        val task = TaskEntity(
            id = 3, title = "Llamar", dueDate = LocalDate.of(2026, 12, 2), priority = TaskPriority.HIGH,
            originalDueDate = LocalDate.of(2026, 11, 29), rescheduleCount = 2, createdAt = now, updatedAt = now,
        )
        assertEquals(task, task.toDto().toEntity())
        val rent = task.copy(repeatRule = RepeatRule.MONTHLY, repeatDay = 31, nextTaskId = 9)
        assertEquals(rent, rent.toDto().toEntity())

        val reminder = ReminderEntity.forHabit(7, LocalTime.of(20, 30), setOf(DayOfWeek.MONDAY), now).copy(id = 4)
        assertEquals(reminder, reminder.toDto().toEntity())
    }

    @Test fun `csv con separador punto y coma, bom y campos escapados`() {
        val habit = HabitEntity(
            id = 1, name = "Correr; 5 km", iconKey = "x", colorArgb = 0, startDate = LocalDate.of(2026, 11, 1),
            frequencyType = FrequencyType.DAILY, createdAt = now, updatedAt = now,
        )
        val file = BackupFile(
            exportedAt = now.toString(),
            habits = listOf(habit.toDto()),
            logs = listOf(HabitLogEntity(habitId = 1, date = LocalDate.of(2026, 11, 2), note = "dijo \"bien\"", loggedAt = now).toDto()),
        )
        val zip = CsvExporter.export(file, emptyMap(), emptyList())
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                entries[entry.name] = input.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertEquals(
            setOf("habitos.csv", "registros.csv", "tareas.csv", "subtareas.csv", "recordatorios.csv", "hitos.csv", "evolucion_mensual.csv"),
            entries.keys,
        )
        val habitos = entries.getValue("habitos.csv")
        assertTrue(habitos.startsWith("﻿id;nombre;"))
        assertTrue(habitos.contains("\"Correr; 5 km\""))
        assertTrue(entries.getValue("registros.csv").contains("\"dijo \"\"bien\"\"\""))
    }
}
