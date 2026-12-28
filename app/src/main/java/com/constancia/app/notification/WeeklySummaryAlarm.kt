package com.constancia.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.constancia.app.R
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.WeeklySummaryCalculator
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToInt

/** Domingo a las 20:00, hora local: aún queda margen para salvar la semana. */
object WeeklySummaryAlarm {
    private const val REQUEST_CODE = 0
    private val AT = LocalTime.of(20, 0)

    fun next(now: ZonedDateTime): ZonedDateTime {
        val sunday = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).with(AT)
        return if (sunday.isAfter(now)) sunday else sunday.plusWeeks(1)
    }

    fun schedule(context: Context) {
        val intent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, WeeklySummaryReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(ZonedDateTime.now()).toInstant().toEpochMilli(), intent)
    }
}

class WeeklySummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WeeklySummaryAlarm.schedule(context)
        runAsync {
            val deps = context.notificationEntryPoint()
            if (!deps.userPreferencesRepository().preferences.first().weeklySummary) return@runAsync
            val histories = deps.habitRepository().getActiveHistories()
            val today = deps.timeProvider().today()
            val summary = WeeklySummaryCalculator.compute(histories, HabitStatsCalculator.weekStart(today), today)
            val rate = summary.rate ?: return@runAsync // semana sin nada programado
            val res = context.resources
            val change = summary.changePoints
            val text = listOfNotNull(
                res.getQuantityString(R.plurals.summary_complete_days, summary.completeDays, summary.completeDays),
                when {
                    change == null || change == 0 -> null
                    change > 0 -> res.getString(R.string.summary_better, change)
                    else -> res.getString(R.string.summary_worse, abs(change))
                },
                summary.worst?.let { res.getString(R.string.summary_focus, it.habit.name) },
            ).joinToString(" ")
            deps.notifier().notifyWeeklySummary(
                res.getString(R.string.summary_notif_title, (rate * 100).roundToInt()),
                text,
            )
        }
    }
}
