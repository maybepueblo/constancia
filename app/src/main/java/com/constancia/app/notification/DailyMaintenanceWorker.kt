package com.constancia.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.constancia.app.widget.refreshWidgets
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Lo que hay que hacer al empezar un día. Idempotente:
 *  1. Pasa a hoy las tareas vencidas con auto-reprogramación.
 *  2. Evalúa hitos (los hábitos de días concretos/semanales avanzan su racha sin registrar nada).
 *  3. Reprograma todas las alarmas como red de seguridad.
 *  4. Redibuja los widgets.
 */
object DailyMaintenance {
    suspend fun run(context: Context) {
        val deps = context.notificationEntryPoint()
        deps.rollOverOverdueTasks()()
        deps.evaluateMilestones().all()
        deps.scheduler().rescheduleAll()
        refreshWidgets(context)
    }
}

/**
 * Alarma justo después de medianoche. Es la vía principal: el trabajo periódico de WorkManager se
 * va desplazando y no sigue los cambios de zona horaria. No necesita permisos (es aproximada).
 */
object MidnightAlarm {
    private const val REQUEST_CODE = 0
    private const val SECONDS_AFTER_MIDNIGHT = 20L

    fun schedule(context: Context) {
        val zone = ZoneId.systemDefault()
        val next = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusSeconds(SECONDS_AFTER_MIDNIGHT)
        val intent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, DayChangeReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), intent)
    }
}

class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MidnightAlarm.schedule(context) // primero la siguiente, por si algo falla después
        runAsync { DailyMaintenance.run(context.applicationContext) }
    }
}

/** Red de seguridad diaria por si el fabricante del móvil descarta la alarma de medianoche. */
class DailyMaintenanceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        MidnightAlarm.schedule(applicationContext)
        WeeklySummaryAlarm.schedule(applicationContext)
        DailyMaintenance.run(applicationContext)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Result.retry()
    }
}

object MaintenanceScheduler {
    private const val UNIQUE_NAME = "daily_maintenance"

    /** Idempotente (KEEP): se llama al arrancar la app y tras reinicios. */
    fun enqueue(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyMaintenanceWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
