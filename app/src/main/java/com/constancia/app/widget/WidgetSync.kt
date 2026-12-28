package com.constancia.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Mantiene los widgets al día mientras el proceso está vivo: lo redibuja si cambia lo que se ve, desde
 * la app o desde una notificación. También al arrancar, por si se quedó atrás con la app cerrada.
 * El cambio de día lo cubren MidnightAlarm y el mantenimiento diario.
 */
object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        StreakWidget.widgetState(app)
            .conflate()
            .onEach { runCatching { StreakWidget.refresh(app) } }
            .launchIn(scope)
        HabitsWidget.widgetState(app)
            .conflate()
            .onEach { runCatching { HabitsWidget().updateAll(app) } }
            .launchIn(scope)
    }
}
