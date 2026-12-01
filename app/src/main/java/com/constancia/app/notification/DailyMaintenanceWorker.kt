package com.constancia.app.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.constancia.app.widget.StreakWidget
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Mantenimiento diario (poco después de medianoche):
 *  1. Pasa a hoy las tareas vencidas con auto-reprogramación.
 *  2. Evalúa hitos (los hábitos de días concretos/semanales avanzan su racha sin registrar nada).
 *  3. Reprograma todas las alarmas como red de seguridad.
 *  4. Redibuja el widget de racha.
 */
class DailyMaintenanceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val deps = applicationContext.notificationEntryPoint()
        deps.rollOverOverdueTasks()()
        deps.evaluateMilestones().all()
        deps.scheduler().rescheduleAll()
        StreakWidget.refresh(applicationContext) // nuevo día: "hoy" cambia aunque no haya datos nuevos
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

object MaintenanceScheduler {
    private const val UNIQUE_NAME = "daily_maintenance"
    private val RUN_AT: LocalTime = LocalTime.of(0, 5)

    /** Idempotente (KEEP): se llama al arrancar la app y tras reinicios. */
    fun enqueue(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyMaintenanceWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delayUntilNextRun().toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun delayUntilNextRun(): Duration {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var next = LocalDate.now(now.zone).atTime(RUN_AT).atZone(now.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }
}
