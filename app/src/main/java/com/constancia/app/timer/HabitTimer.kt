package com.constancia.app.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.usecase.habit.LogAmountUseCase
import com.constancia.app.notification.AlarmReminderScheduler
import com.constancia.app.notification.ReminderNotifier
import com.constancia.app.notification.notificationEntryPoint
import com.constancia.app.notification.runAsync
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Temporizador en marcha o en pausa. Se guarda la hora de inicio, no un contador que haya que mantener. */
data class TimerState(
    val habitId: Long,
    /** Día al que se apunta: el que era al empezar, aunque termine pasada la medianoche. */
    val date: LocalDate,
    val targetMs: Long,
    val accumulatedMs: Long,
    /** null = en pausa. */
    val runningSinceMs: Long?,
) {
    val isRunning: Boolean get() = runningSinceMs != null
    fun elapsed(nowMs: Long): Long =
        (accumulatedMs + (runningSinceMs?.let { (nowMs - it).coerceAtLeast(0) } ?: 0)).coerceAtMost(targetMs)
    fun remaining(nowMs: Long): Long = targetMs - elapsed(nowMs)
    fun endsAt(): Long? = runningSinceMs?.let { it + targetMs - accumulatedMs }

    fun encode() = listOf(habitId, date.toEpochDay(), targetMs, accumulatedMs, runningSinceMs ?: -1).joinToString(",")

    companion object {
        const val MINUTE_MS = 60_000L

        fun decode(raw: String): TimerState? {
            val v = raw.split(",").mapNotNull { it.toLongOrNull() }
            if (v.size != 5) return null
            return TimerState(v[0], LocalDate.ofEpochDay(v[1]), v[2], v[3], v[4].takeIf { it >= 0 })
        }
    }
}

/**
 * Un temporizador a la vez, para los hábitos de tiempo. No necesita que la app siga viva: la cuenta
 * atrás la pinta el sistema en la notificación y una alarma marca el hábito al terminar.
 */
@Singleton
class HabitTimer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val habits: HabitRepository,
    private val logAmount: LogAmountUseCase,
    private val time: TimeProvider,
    private val notifier: ReminderNotifier,
) {
    private val key = stringPreferencesKey("timer")
    private val mutex = Mutex()
    private val alarms: AlarmManager = context.getSystemService(AlarmManager::class.java)

    val state: Flow<TimerState?> =
        dataStore.data.map { prefs -> prefs[key]?.let(TimerState::decode) }.distinctUntilChanged()

    private fun nowMs() = time.now().toEpochMilli()

    /** Cronometra lo que falta hoy. Si había otro en marcha, lo guarda antes. */
    suspend fun start(habitId: Long) = mutex.withLock {
        val habit = habits.getHabit(habitId)?.takeIf { it.kind == HabitKind.TIME } ?: return@withLock
        settle(state.first())
        val today = time.today()
        val left = habit.targetOrOne - (habits.getLog(habitId, today)?.amount ?: 0)
        if (left > 0) update(TimerState(habitId, today, left * TimerState.MINUTE_MS, 0, nowMs()))
    }

    suspend fun pause() = mutex.withLock {
        val s = state.first()?.takeIf { it.isRunning } ?: return@withLock
        val now = nowMs()
        update(s.copy(accumulatedMs = s.elapsed(now), runningSinceMs = null))
    }

    suspend fun resume() = mutex.withLock {
        val s = state.first()?.takeIf { !it.isRunning } ?: return@withLock
        update(s.copy(runningSinceMs = nowMs()))
    }

    /** Termina antes de tiempo y apunta los minutos hechos. */
    suspend fun stop() = mutex.withLock { settle(state.first()) }

    /** Si ya se ha cumplido el tiempo, marca el hábito. Lo llaman la alarma y la pantalla: es idempotente. */
    suspend fun finishIfDue() = mutex.withLock {
        val s = state.first() ?: return@withLock
        if (s.remaining(nowMs()) > 0) {
            if (s.isRunning) update(s) // la alarma llegó antes de tiempo (cambio de hora)
            return@withLock
        }
        settle(s)
        habits.getHabit(s.habitId)?.let { notifier.notifyTimerDone(it) }
    }

    /** Tras reiniciar el móvil: repone la alarma y la notificación. */
    suspend fun restore() {
        finishIfDue()
        mutex.withLock { state.first()?.let { update(it) } }
    }

    private suspend fun settle(s: TimerState?) {
        if (s == null) return
        dataStore.edit { it.remove(key) }
        alarms.cancel(alarmIntent())
        notifier.cancelTimer()
        val minutes = (s.elapsed(nowMs()).toDouble() / TimerState.MINUTE_MS).roundToInt()
        if (minutes > 0) logAmount.add(s.habitId, s.date, minutes)
    }

    private suspend fun update(s: TimerState) {
        dataStore.edit { it[key] = s.encode() }
        val end = s.endsAt()
        if (end == null) alarms.cancel(alarmIntent()) else setAlarm(end)
        val minutesLeft = ((s.remaining(nowMs()) + TimerState.MINUTE_MS - 1) / TimerState.MINUTE_MS).toInt()
        habits.getHabit(s.habitId)?.let { notifier.notifyTimer(it, end, minutesLeft) }
    }

    private fun setAlarm(atMillis: Long) {
        try {
            if (AlarmReminderScheduler.canScheduleExactAlarms(context)) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarmIntent())
                return
            }
        } catch (_: SecurityException) {
            // Permiso retirado justo ahora: se usa la aproximada.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarmIntent())
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_FINISH),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Fin del tiempo y botones de la notificación. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = context.notificationEntryPoint().habitTimer()
        runAsync {
            when (intent.action) {
                ACTION_FINISH -> timer.finishIfDue()
                ACTION_PAUSE -> timer.pause()
                ACTION_RESUME -> timer.resume()
                ACTION_STOP -> timer.stop()
            }
        }
    }

    companion object {
        const val ACTION_FINISH = "com.constancia.app.action.TIMER_FINISH"
        const val ACTION_PAUSE = "com.constancia.app.action.TIMER_PAUSE"
        const val ACTION_RESUME = "com.constancia.app.action.TIMER_RESUME"
        const val ACTION_STOP = "com.constancia.app.action.TIMER_STOP"
    }
}
