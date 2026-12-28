package com.constancia.app.data.backup

import com.constancia.app.domain.stats.HabitStats
import com.constancia.app.domain.stats.MonthRate
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * Exportación "toda la información posible": un ZIP con varios CSV.
 * Separador ';' y UTF-8 con BOM para que Excel en español lo abra bien (tildes y columnas).
 */
object CsvExporter {

    private const val SEP = ";"
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun export(
        data: BackupFile,
        stats: Map<Long, HabitStats>,
        monthly: List<MonthRate>,
    ): ByteArray {
        val habitNames = data.habits.associate { it.id to it.name }
        val taskTitles = data.tasks.associate { it.id to it.title }
        val locale = Locale.getDefault()
        fun dayName(date: String) = runCatching {
            LocalDate.parse(date).dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        }.getOrDefault("")
        fun pct(value: Float?) = value?.let { (it * 100).roundToInt().toString() } ?: ""

        val files = linkedMapOf<String, List<List<Any?>>>()

        files["habitos.csv"] = listOf(
            listOf(
                "id", "nombre", "descripcion", "categoria", "icono", "color", "fecha_inicio", "frecuencia",
                "dias", "veces_por_semana", "archivado", "creado", "dias_de_trayectoria", "racha_actual_dias",
                "mejor_racha_dias", "fuerza_0_100", "constancia_semana_pct", "constancia_mes_pct",
                "constancia_total_pct", "total_completados", "tipo", "objetivo", "unidad", "momento",
            ),
        ) + data.habits.map { h ->
            val s = stats[h.id]
            listOf(
                h.id, h.name, h.description, h.category, h.iconKey, "#%08X".format(h.colorArgb), h.startDate,
                frequencyLabel(h.frequencyType), daysLabel(h.daysOfWeekMask, h.frequencyType), h.timesPerWeek,
                yesNo(h.archived), h.createdAt, s?.trajectory?.totalDays, s?.streak?.currentDays,
                s?.streak?.bestDays, s?.strength, pct(s?.weekRate), pct(s?.monthRate), pct(s?.overallRate),
                s?.totalCompletions, kindLabel(h.kind), h.target, if (h.kind == "TIME") "minutos" else h.unit,
                dayPartLabel(h.dayPart),
            )
        }

        files["registros.csv"] = listOf(
            listOf("habito_id", "habito", "fecha", "dia_semana", "estado", "nota", "registrado_en", "cantidad"),
        ) + data.logs.map { l ->
            listOf(
                l.habitId, habitNames[l.habitId], l.date, dayName(l.date),
                statusLabel(l.status), l.note, l.loggedAt, l.amount,
            )
        }

        files["tareas.csv"] = listOf(
            listOf(
                "id", "titulo", "notas", "fecha", "prioridad", "completada", "completada_en",
                "reprogramar_automaticamente", "fecha_original", "veces_pospuesta", "creada", "se_repite",
            ),
        ) + data.tasks.map { t ->
            listOf(
                t.id, t.title, t.notes, t.dueDate, priorityLabel(t.priority), yesNo(t.completed), t.completedAt,
                yesNo(t.autoReschedule), t.originalDueDate, t.rescheduleCount, t.createdAt,
                repeatLabel(t.repeat),
            )
        }

        files["subtareas.csv"] = listOf(listOf("tarea_id", "tarea", "posicion", "titulo", "completada")) +
            data.subtasks.map { s -> listOf(s.taskId, taskTitles[s.taskId], s.position, s.title, yesNo(s.completed)) }

        files["recordatorios.csv"] = listOf(listOf("id", "tipo", "pertenece_a", "hora", "dias", "activo")) +
            data.reminders.map { r ->
                val habit = r.habitId != null
                listOf(
                    r.id, if (habit) "habito" else "tarea",
                    if (habit) habitNames[r.habitId] else taskTitles[r.taskId],
                    r.time, if (habit) daysLabel(r.daysOfWeekMask, "SPECIFIC_DAYS") else "", yesNo(r.enabled),
                )
            }

        files["hitos.csv"] = listOf(listOf("habito_id", "habito", "hito_dias", "conseguido_el")) +
            data.milestones.map { m ->
                listOf(m.habitId, habitNames[m.habitId], milestoneDays(m.type), m.achievedOn)
            }

        files["evolucion_mensual.csv"] = listOf(listOf("mes", "constancia_global_pct")) +
            monthly.map { listOf(it.month.toString(), pct(it.rate)) }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, rows) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(BOM)
                zip.write(rows.joinToString("\r\n") { row -> row.joinToString(SEP) { escape(it) } }.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun escape(value: Any?): String {
        val text = value?.toString() ?: return ""
        val needsQuotes = text.contains(SEP) || text.contains('"') || text.contains('\n') || text.contains('\r')
        return if (needsQuotes) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    private fun yesNo(value: Boolean) = if (value) "si" else "no"

    private fun frequencyLabel(type: String) = when (type) {
        "DAILY" -> "diaria"
        "SPECIFIC_DAYS" -> "dias concretos"
        "TIMES_PER_WEEK" -> "veces por semana"
        else -> type
    }

    private fun daysLabel(mask: Int, type: String): String {
        if (type != "SPECIFIC_DAYS") return ""
        val names = listOf("L", "M", "X", "J", "V", "S", "D")
        return names.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(" ")
    }

    private fun kindLabel(kind: String) = when (kind) {
        "COUNT" -> "cantidad"
        "TIME" -> "tiempo"
        "AVOID" -> "a evitar"
        else -> "si o no"
    }

    private fun dayPartLabel(part: String) = when (part) {
        "MORNING" -> "mañana"
        "AFTERNOON" -> "tarde"
        "NIGHT" -> "noche"
        else -> ""
    }

    private fun statusLabel(status: String) = when (status) {
        "DONE" -> "cumplido"
        "PARTIAL" -> "a medias"
        "RELAPSED" -> "recaida"
        else -> "justificado"
    }

    private fun repeatLabel(rule: String?) = when (rule) {
        "DAILY" -> "cada dia"
        "WEEKDAYS" -> "de lunes a viernes"
        "WEEKLY" -> "cada semana"
        "MONTHLY" -> "cada mes"
        "YEARLY" -> "cada año"
        else -> ""
    }

    private fun priorityLabel(level: Int) = when (level) {
        0 -> "baja"
        2 -> "alta"
        else -> "media"
    }

    private fun milestoneDays(type: String) = when (type) {
        "DAYS_7" -> 7
        "DAYS_21" -> 21
        "DAYS_30" -> 30
        "DAYS_90" -> 90
        "MONTHS_6" -> 180
        "YEAR_1" -> 365
        else -> 0
    }
}
