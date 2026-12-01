package com.constancia.app.widget

import android.content.Context
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.widgetPose
import com.constancia.app.notification.notificationEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Mantiene el widget al día mientras el proceso está vivo: cambios en hábitos o registros (desde
 * la app o una notificación) o en el color del widget lo redibujan, solo si cambia lo que se ve.
 * El cambio de día lo cubre el mantenimiento diario de las 00:05.
 */
object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var started = false

    /** Lo que se ve en el widget: postura, número y color. */
    private data class Visible(val pose: Any, val days: Int, val color: Int)

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val deps = app.notificationEntryPoint()
        combine(
            deps.habitRepository().observeActiveHistories(),
            deps.userPreferencesRepository().preferences,
        ) { histories, prefs ->
            val streak = GlobalStreakCalculator.compute(histories, deps.timeProvider().today())
            Visible(streak.widgetPose(), streak.currentDays, StreakWidget.widgetBaseColor(app, prefs))
        }
            .distinctUntilChanged()
            .drop(1) // el primer valor ya lo pinta el propio widget
            .conflate()
            .onEach { runCatching { StreakWidget.refresh(app) } }
            .launchIn(scope)
    }
}
