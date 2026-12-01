package com.constancia.app.widget

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.stats.widgetPose
import com.constancia.app.notification.notificationEntryPoint
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Widget de racha al estilo Duolingo: solo Sísifo y el número dentro de la roca.
 * - Sin racha: saluda. - Racha en juego: empuja (colores apagados y "!"). - Hoy completado: cima.
 * El color base es el de la zona "Widget" de Personalización. Tocarlo abre la app.
 */
class StreakWidget : GlanceAppWidget() {

    // Exact: se redibuja con el tamaño real al redimensionarlo, para que no se deforme.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = context.notificationEntryPoint()
        val streak = GlobalStreakCalculator.compute(
            deps.habitRepository().getActiveHistories(),
            deps.timeProvider().today(),
        )
        val baseColor = widgetBaseColor(context, deps.userPreferencesRepository().preferences.first())
        val pose = streak.widgetPose()
        val description = describe(context, streak, pose)
        val density = context.resources.displayMetrics.density

        provideContent {
            val size = LocalSize.current
            val bitmap = remember(size, pose, streak.currentDays, baseColor) {
                WidgetRenderer.render(
                    widthPx = size.width.toPx(density),
                    heightPx = size.height.toPx(density),
                    pose = pose,
                    streakDays = streak.currentDays,
                    baseColor = baseColor,
                )
            }
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = description,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity<MainActivity>()),
            )
        }
    }

    companion object {
        /** Refresca todas las instancias del widget. */
        suspend fun refresh(context: Context) = StreakWidget().updateAll(context)

        /** Color de la zona Widget; con Material You, el color principal del fondo de pantalla. */
        fun widgetBaseColor(context: Context, prefs: UserPreferences): Int =
            prefs.themeColors?.widget
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    dynamicLightColorScheme(context).primary.toArgb()
                } else {
                    ThemePreset.DEFAULT.colors!!.widget
                }

        private fun describe(context: Context, streak: GlobalStreak, pose: WidgetPose): String {
            val res = context.resources
            val days = "${streak.currentDays} " +
                res.getQuantityString(R.plurals.widget_streak_days, streak.currentDays)
            return when (pose) {
                WidgetPose.WAVING -> res.getString(R.string.a11y_widget_waving)
                WidgetPose.PUSHING -> res.getString(R.string.a11y_widget_pushing, days)
                WidgetPose.SUMMIT -> res.getString(R.string.a11y_widget_summit, days)
            }
        }
    }
}

private fun Dp.toPx(density: Float): Int = (value * density).roundToInt().coerceAtLeast(1)

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}
