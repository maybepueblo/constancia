package com.constancia.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * true si el usuario ha activado "Quitar animaciones" (o escala de animación 0) en Ajustes.
 * Con ello se omiten el confeti y los rebotes decorativos; la información sigue siendo la misma.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

fun isReduceMotionEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
