package com.constancia.app.widget

import android.content.Context
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.notification.notificationEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Mantiene el widget al día mientras el proceso está vivo: cualquier cambio en hábitos o
 * registros (desde la app, el widget o una notificación) recalcula la racha y, si cambia lo que
 * se ve, redibuja el widget. El cambio de día lo cubre el mantenimiento diario.
 */
object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val deps = app.notificationEntryPoint()
        deps.habitRepository().observeActiveHistories()
            .map { GlobalStreakCalculator.compute(it, deps.timeProvider().today()) }
            .distinctUntilChanged()
            .drop(1) // el primer valor ya lo pinta el propio widget al crearse
            .conflate()
            .onEach { runCatching { StreakWidget.refresh(app) } }
            .launchIn(scope)
    }
}
